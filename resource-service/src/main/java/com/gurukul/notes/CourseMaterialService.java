package com.gurukul.notes;

import com.gurukul.attendance.AttendanceService;
import com.gurukul.dto.CourseMaterialDto;
import com.gurukul.dto.CourseRosterDto;
import com.gurukul.dto.SearchHitDto;
import com.gurukul.notifications.NotificationService;
import com.gurukul.search.SearchService;
import com.gurukul.util.CorrelationUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
public class CourseMaterialService {

    private final CourseMaterialRepository repository;
    private final SearchService searchService;
    private final MinioStorageClient minioStorageClient;
    private final AttendanceService attendanceService;
    private final NotificationService notificationService;
    private final Path uploadRoot;

    public CourseMaterialService(
            CourseMaterialRepository repository,
            SearchService searchService,
            MinioStorageClient minioStorageClient,
            AttendanceService attendanceService,
            NotificationService notificationService,
            @Value("${app.materials.upload-dir:./uploads/materials}") String uploadDir) {
        this.repository = repository;
        this.searchService = searchService;
        this.minioStorageClient = minioStorageClient;
        this.attendanceService = attendanceService;
        this.notificationService = notificationService;
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @CacheEvict(cacheNames = "materials:list", allEntries = true)
    public CourseMaterialDto uploadMaterial(Long companyId, String userId, String username,
                                            String courseId, String courseTitle,
                                            String title, String description,
                                            MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Material file is required");
        }
        String originalName = StringUtils.cleanPath(file.getOriginalFilename() != null ? file.getOriginalFilename() : "material.bin");
        if (originalName.contains("..")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file name");
        }
        String normalizedCourseId = StringUtils.hasText(courseId) ? courseId.trim() : "general";
        String resolvedTitle = StringUtils.hasText(title) ? title.trim() : originalName;
        String contentType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : "application/octet-stream";

        Path targetDir = uploadRoot.resolve(String.valueOf(companyId)).resolve(normalizedCourseId).normalize();
        if (!targetDir.startsWith(uploadRoot)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid storage path");
        }

        String storedFileName = UUID.randomUUID().toString().replace("-", "").substring(0, 12) + "-" + originalName;
        Path targetFile = targetDir.resolve(storedFileName).normalize();

        String extractedText = "";
        String storageLocation = targetFile.toString();
        try {
            Files.createDirectories(targetDir);
            Files.copy(file.getInputStream(), targetFile, StandardCopyOption.REPLACE_EXISTING);
            extractedText = extractSearchableText(originalName, contentType, targetFile);
            if (minioStorageClient.isEnabled()) {
                String objectKey = companyId + "/" + normalizedCourseId + "/" + storedFileName;
                try (var stream = Files.newInputStream(targetFile)) {
                    var minioUri = minioStorageClient.uploadObject(objectKey, stream, Files.size(targetFile), contentType);
                    if (minioUri.isPresent()) {
                        storageLocation = minioUri.get();
                        Files.deleteIfExists(targetFile);
                    }
                }
            }
        } catch (IOException ex) {
            log.error("[corrId={}] MATERIAL_UPLOAD_IO_ERROR file={}", CorrelationUtils.currentOrNone(), originalName, ex);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to store material file");
        }

        Instant now = Instant.now();
        CourseMaterial saved = repository.save(CourseMaterial.builder()
                .companyId(companyId)
                .courseId(normalizedCourseId)
                .courseTitle(StringUtils.hasText(courseTitle) ? courseTitle.trim() : null)
                .title(resolvedTitle)
                .description(StringUtils.hasText(description) ? description.trim() : null)
                .fileName(originalName)
                .contentType(contentType)
                .fileSize(file.getSize())
                .storagePath(storageLocation)
                .extractedText(extractedText)
                .uploadedByUserId(userId)
                .uploadedByUsername(username)
                .createdAt(now)
                .updatedAt(now)
                .build());

        searchService.indexMaterial(
                saved.getMaterialId(), companyId, normalizedCourseId, saved.getCourseTitle(),
                saved.getTitle(), saved.getDescription(), saved.getFileName(), extractedText);

        for (CourseRosterDto member : attendanceService.listRoster(companyId, normalizedCourseId)) {
            if (!userId.equals(member.studentUserId())) {
                notificationService.notifyUserAsync(
                        companyId,
                        member.studentUserId(),
                        member.studentUsername(),
                        "COURSE_MATERIAL",
                        "New Study Material in " + (saved.getCourseTitle() != null ? saved.getCourseTitle() : normalizedCourseId),
                        username + " shared \"" + saved.getTitle() + "\" (" + saved.getFileName() + ").",
                        "/courses");
            }
        }

        log.info("[corrId={}] MATERIAL_UPLOADED materialId={} courseId={} file='{}' by={}",
                CorrelationUtils.currentOrNone(), saved.getMaterialId(), normalizedCourseId, originalName, username);

        return toDto(saved);
    }

    @Cacheable(cacheNames = "materials:list", key = "#companyId + ':' + (#courseId == null ? '' : #courseId.trim())")
    public List<CourseMaterialDto> listMaterials(Long companyId, String courseId) {
        List<CourseMaterial> rows = StringUtils.hasText(courseId)
                ? repository.findByCompanyIdAndCourseIdOrderByCreatedAtDesc(companyId, courseId.trim())
                : repository.findByCompanyIdOrderByCreatedAtDesc(companyId);
        return rows.stream().map(this::toDto).toList();
    }

    public MaterialDownload loadMaterial(Long companyId, String materialId) {
        CourseMaterial material = repository.findByMaterialIdAndCompanyId(materialId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course material not found"));
        if (material.getStoragePath() != null && material.getStoragePath().startsWith("minio://")) {
            String objectKey = extractMinioObjectKey(material.getStoragePath());
            Resource minioRes = minioStorageClient.loadObject(objectKey)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                            "Object storage temporarily unavailable"));
            return new MaterialDownload(material.getFileName(), material.getContentType(), minioRes);
        }
        Path path = Paths.get(material.getStoragePath());
        if (!Files.exists(path)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Stored material file not found");
        }
        return new MaterialDownload(material.getFileName(), material.getContentType(), new FileSystemResource(path));
    }

    @CacheEvict(cacheNames = "materials:list", allEntries = true)
    public void deleteMaterial(Long companyId, String materialId) {
        CourseMaterial material = repository.findByMaterialIdAndCompanyId(materialId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course material not found"));
        if (material.getStoragePath() != null && material.getStoragePath().startsWith("minio://")) {
            minioStorageClient.deleteObject(extractMinioObjectKey(material.getStoragePath()));
        } else {
            try {
                Files.deleteIfExists(Paths.get(material.getStoragePath()));
            } catch (IOException ex) {
                log.warn("[corrId={}] Failed to delete material file path={}",
                        CorrelationUtils.currentOrNone(), material.getStoragePath());
            }
        }
        repository.delete(material);
        searchService.deleteMaterial(materialId);
    }

    private String extractMinioObjectKey(String minioUri) {
        int firstSlash = minioUri.indexOf('/', "minio://".length());
        return firstSlash > 0 ? minioUri.substring(firstSlash + 1) : minioUri;
    }

    public List<SearchHitDto> fallbackSearchMaterials(Long companyId, String query, String courseId) {
        String q = query.toLowerCase(Locale.ROOT);
        List<CourseMaterial> rows = StringUtils.hasText(courseId)
                ? repository.findByCompanyIdAndCourseIdOrderByCreatedAtDesc(companyId, courseId.trim())
                : repository.findByCompanyIdOrderByCreatedAtDesc(companyId);
        return rows.stream()
                .filter(m -> containsIgnoreCase(m.getTitle(), q)
                        || containsIgnoreCase(m.getFileName(), q)
                        || containsIgnoreCase(m.getDescription(), q)
                        || containsIgnoreCase(m.getExtractedText(), q))
                .limit(15)
                .map(m -> new SearchHitDto(
                        m.getMaterialId(),
                        "MATERIAL",
                        m.getTitle(),
                        m.getFileName(),
                        m.getDescription() != null ? m.getDescription() : m.getFileName(),
                        m.getCourseId(),
                        m.getCourseTitle() != null ? m.getCourseTitle() : ""
                ))
                .toList();
    }

    private String extractSearchableText(String fileName, String contentType, Path file) throws IOException {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (contentType.startsWith("text/")
                || lower.endsWith(".md")
                || lower.endsWith(".txt")
                || lower.endsWith(".csv")
                || lower.endsWith(".json")) {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            return raw.length() > 20000 ? raw.substring(0, 20000) : raw;
        }
        return "";
    }

    private boolean containsIgnoreCase(String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }

    private CourseMaterialDto toDto(CourseMaterial m) {
        return new CourseMaterialDto(
                m.getMaterialId(), m.getCompanyId(), m.getCourseId(), m.getCourseTitle(),
                m.getTitle(), m.getDescription(), m.getFileName(), m.getContentType(),
                m.getFileSize(), m.getUploadedByUserId(), m.getUploadedByUsername(), m.getCreatedAt());
    }

    public record MaterialDownload(String fileName, String contentType, Resource resource) {
    }
}
