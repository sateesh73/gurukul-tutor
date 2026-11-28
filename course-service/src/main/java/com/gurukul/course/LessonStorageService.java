package com.gurukul.course;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

/**
 * Handles validation and storage of uploaded lesson video files.
 * Package-protected within the course feature package.
 */
@Service
class LessonStorageService {

    private static final Set<String> ALLOWED_VIDEO_TYPES = Set.of(
            "video/mp4", "video/webm", "video/quicktime", "video/x-matroska"
    );

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            ".mp4", ".webm", ".mov", ".mkv"
    );

    private final Path rootLocation;

    LessonStorageService(@Value("${app.media.upload-dir:./uploads/courses}") String uploadDir) {
        this.rootLocation = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    StoredVideo storeVideo(Long companyId, String courseId, String lessonId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Video file must not be empty.");
        }

        String originalName = StringUtils.cleanPath(
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "video.mp4");
        if (originalName.contains("..")) {
            throw new IllegalArgumentException("Invalid file name: " + originalName);
        }

        String contentType = file.getContentType();
        String lowerName = originalName.toLowerCase();
        boolean validExtension = ALLOWED_EXTENSIONS.stream().anyMatch(lowerName::endsWith);
        boolean validContentType = contentType != null && ALLOWED_VIDEO_TYPES.contains(contentType.toLowerCase());
        if (!validContentType && !validExtension) {
            throw new IllegalArgumentException("Unsupported video format. Allowed: mp4, webm, mov, mkv.");
        }

        String safeFileName = UUID.randomUUID() + "-" + originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
        Path targetDir = rootLocation.resolve(Path.of(String.valueOf(companyId), courseId, lessonId)).normalize();
        if (!targetDir.startsWith(rootLocation)) {
            throw new IllegalArgumentException("Invalid storage path.");
        }

        try {
            Files.createDirectories(targetDir);
            Path targetFile = targetDir.resolve(safeFileName);
            Files.copy(file.getInputStream(), targetFile, StandardCopyOption.REPLACE_EXISTING);
            String relativeUrl = "/media/" + companyId + "/" + courseId + "/" + lessonId + "/" + safeFileName;
            return new StoredVideo(relativeUrl, contentType != null ? contentType : "video/mp4", file.getSize());
        } catch (IOException e) {
            throw new IllegalStateException("Failed to store video file.", e);
        }
    }

    record StoredVideo(String videoUrl, String contentType, long fileSizeBytes) {
    }
}
