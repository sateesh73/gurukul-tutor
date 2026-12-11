package com.gurukul.course;

import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.LessonType;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.UpsertLessonRequest;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Service implementation for company-scoped Course CRUD, curriculum, batch, instructor, and Lesson CRUD/upload.
 * Package-protected within the course feature package.
 */
@Service
@RequiredArgsConstructor
class CourseServiceImpl implements CourseService {

    private final CourseRepository courseRepository;
    private final LessonStorageService lessonStorageService;

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public CourseDto create(Long companyId, CreateCourseRequest request) {
        return create(companyId, null, request);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public CourseDto create(Long companyId, String creatorUserId, CreateCourseRequest request) {
        String trimmedName = request.name().trim();
        if (courseRepository.existsByCompanyIdAndNameIgnoreCase(companyId, trimmedName)) {
            throw new DuplicateResourceException("Course already exists in company with name: " + trimmedName);
        }

        Set<String> instructors = request.instructorIds() != null
                ? new LinkedHashSet<>(request.instructorIds())
                : new LinkedHashSet<>();
        if (instructors.isEmpty() && creatorUserId != null && !creatorUserId.isBlank()) {
            instructors.add(creatorUserId);
        }

        LocalDateTime now = LocalDateTime.now();
        Course course = Course.builder()
                .companyId(companyId)
                .name(trimmedName)
                .description(request.description())
                .price(request.price())
                .subscriptionPackage(request.subscriptionPackage() != null
                        ? request.subscriptionPackage()
                        : SubscriptionPackage.NONE)
                .status(request.status() != null ? request.status() : CourseStatus.DRAFT)
                .category(request.category())
                .targetGroup(request.targetGroup())
                .tags(request.tags() != null ? List.copyOf(request.tags()) : List.of())
                .batchIds(request.batchIds() != null ? new LinkedHashSet<>(request.batchIds()) : new LinkedHashSet<>())
                .instructorIds(instructors)
                .modules(toModules(request.modules()))
                .createdAt(now)
                .updatedAt(now)
                .build();

        return toDto(courseRepository.save(course));
    }

    @Override
    @Cacheable(cacheNames = "courses:byCompany", key = "#companyId")
    public List<CourseDto> findAllByCompany(Long companyId) {
        return courseRepository.findByCompanyId(companyId).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    @Cacheable(cacheNames = "courses:published", key = "#companyId")
    public List<CourseDto> findPublishedByCompany(Long companyId) {
        return courseRepository.findByCompanyIdAndStatus(companyId, CourseStatus.PUBLISHED).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public Page<CourseDto> findAllByCompany(Long companyId, Pageable pageable) {
        return courseRepository.findByCompanyId(companyId, pageable).map(this::toDto);
    }

    @Override
    public Page<CourseDto> findPublishedByCompany(Long companyId, Pageable pageable) {
        return courseRepository.findByCompanyIdAndStatus(companyId, CourseStatus.PUBLISHED, pageable).map(this::toDto);
    }

    @Override
    public CourseDto findById(Long companyId, String courseId) {
        return findById(companyId, courseId, true);
    }

    @Override
    @Cacheable(cacheNames = "courses:byId", key = "#companyId + ':' + #courseId + ':' + #includeUnpublished")
    public CourseDto findById(Long companyId, String courseId, boolean includeUnpublished) {
        Course course = getCourseForCompany(companyId, courseId);
        if (!includeUnpublished && course.getStatus() != CourseStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Course not found with id: " + courseId);
        }
        return toDto(course);
    }

    @Override
    public List<CourseDto> findByCompanyAndSubscriptionPackage(Long companyId, SubscriptionPackage subscriptionPackage,
                                                               boolean includeUnpublished) {
        List<Course> courses = includeUnpublished
                ? courseRepository.findByCompanyIdAndSubscriptionPackage(companyId, subscriptionPackage)
                : courseRepository.findByCompanyIdAndStatusAndSubscriptionPackage(companyId, CourseStatus.PUBLISHED, subscriptionPackage);
        return courses.stream().map(this::toDto).toList();
    }

    @Override
    public List<CourseDto> findByCompanyAndBatchId(Long companyId, String batchId, boolean includeUnpublished) {
        List<Course> courses = includeUnpublished
                ? courseRepository.findByCompanyIdAndBatchIdsContaining(companyId, batchId)
                : courseRepository.findByCompanyIdAndStatusAndBatchIdsContaining(companyId, CourseStatus.PUBLISHED, batchId);
        return courses.stream().map(this::toDto).toList();
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public CourseDto update(Long companyId, String courseId, CreateCourseRequest request) {
        return update(companyId, courseId, null, true, request);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public CourseDto update(Long companyId, String courseId, String callerUserId, boolean canManageAll, CreateCourseRequest request) {
        Course course = getCourseForCompany(companyId, courseId);
        verifyInstructorAccess(course, callerUserId, canManageAll);

        String trimmedName = request.name().trim();
        if (courseRepository.existsByCompanyIdAndNameIgnoreCaseAndCourseIdNot(companyId, trimmedName, courseId)) {
            throw new DuplicateResourceException("Course already exists in company with name: " + trimmedName);
        }

        course.setName(trimmedName);
        course.setDescription(request.description());
        course.setPrice(request.price());
        course.setSubscriptionPackage(request.subscriptionPackage() != null
                ? request.subscriptionPackage()
                : SubscriptionPackage.NONE);
        if (request.status() != null) {
            course.setStatus(request.status());
        }
        course.setCategory(request.category());
        course.setTargetGroup(request.targetGroup());
        course.setTags(request.tags() != null ? List.copyOf(request.tags()) : List.of());
        if (request.batchIds() != null) {
            course.setBatchIds(new LinkedHashSet<>(request.batchIds()));
        }
        if (request.instructorIds() != null) {
            course.setInstructorIds(new LinkedHashSet<>(request.instructorIds()));
        }
        if (request.modules() != null) {
            course.setModules(toModules(request.modules()));
        }
        course.setUpdatedAt(LocalDateTime.now());

        return toDto(courseRepository.save(course));
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public CourseDto updateStatus(Long companyId, String courseId, CourseStatus status) {
        return updateStatus(companyId, courseId, null, true, status);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public CourseDto updateStatus(Long companyId, String courseId, String callerUserId, boolean canManageAll, CourseStatus status) {
        Course course = getCourseForCompany(companyId, courseId);
        verifyInstructorAccess(course, callerUserId, canManageAll);
        course.setStatus(status);
        course.setUpdatedAt(LocalDateTime.now());
        return toDto(courseRepository.save(course));
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public void delete(Long companyId, String courseId) {
        delete(companyId, courseId, null, true);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public void delete(Long companyId, String courseId, String callerUserId, boolean canManageAll) {
        Course course = getCourseForCompany(companyId, courseId);
        verifyInstructorAccess(course, callerUserId, canManageAll);
        courseRepository.delete(course);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public int archiveAllByCompany(Long companyId) {
        List<Course> courses = courseRepository.findByCompanyId(companyId);
        int archived = 0;
        for (Course course : courses) {
            if (course.getStatus() != CourseStatus.ARCHIVED) {
                course.setStatus(CourseStatus.ARCHIVED);
                courseRepository.save(course);
                archived++;
            }
        }
        return archived;
    }

    // --- Lesson CRUD & Media Upload ---

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public LessonDto addLesson(Long companyId, String callerUserId, boolean canManageAll,
                               String courseId, String moduleId, UpsertLessonRequest request) {
        Course course = getCourseForCompany(companyId, courseId);
        verifyInstructorAccess(course, callerUserId, canManageAll);

        Course.CourseModule module = findModule(course, moduleId);
        validateLessonContent(request.type(), request.textContent(), request.videoUrl());

        String lessonId = StringUtils.hasText(request.lessonId())
                ? request.lessonId().trim()
                : "les-" + UUID.randomUUID().toString().substring(0, 8);

        if (module.getLessons() == null) {
            module.setLessons(new ArrayList<>());
        }
        if (module.getLessons().stream().anyMatch(l -> l.getLessonId().equals(lessonId))) {
            throw new DuplicateResourceException("Lesson already exists in module with id: " + lessonId);
        }

        Course.Lesson lesson = Course.Lesson.builder()
                .lessonId(lessonId)
                .title(request.title().trim())
                .type(request.type())
                .durationMinutes(request.durationMinutes())
                .preview(request.preview())
                .textContent(request.textContent())
                .videoUrl(request.videoUrl())
                .contentType(request.type() == LessonType.TEXT ? "text/markdown" : null)
                .build();

        module.getLessons().add(lesson);
        course.setUpdatedAt(LocalDateTime.now());
        courseRepository.save(course);
        return toLessonDto(lesson);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public LessonDto uploadVideoLesson(Long companyId, String callerUserId, boolean canManageAll,
                                       String courseId, String moduleId, String title,
                                       int durationMinutes, boolean preview, String textContent, MultipartFile file) {
        if (!StringUtils.hasText(title)) {
            throw new IllegalArgumentException("Lesson title is required.");
        }
        Course course = getCourseForCompany(companyId, courseId);
        verifyInstructorAccess(course, callerUserId, canManageAll);
        Course.CourseModule module = findModule(course, moduleId);

        String lessonId = "les-" + UUID.randomUUID().toString().substring(0, 8);
        LessonStorageService.StoredVideo stored = lessonStorageService.storeVideo(companyId, courseId, lessonId, file);

        Course.Lesson lesson = Course.Lesson.builder()
                .lessonId(lessonId)
                .title(title.trim())
                .type(LessonType.VIDEO)
                .durationMinutes(Math.max(0, durationMinutes))
                .preview(preview)
                .textContent(textContent)
                .videoUrl(stored.videoUrl())
                .contentType(stored.contentType())
                .fileSizeBytes(stored.fileSizeBytes())
                .build();

        if (module.getLessons() == null) {
            module.setLessons(new ArrayList<>());
        }
        module.getLessons().add(lesson);
        course.setUpdatedAt(LocalDateTime.now());
        courseRepository.save(course);
        return toLessonDto(lesson);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public LessonDto replaceLessonVideo(Long companyId, String callerUserId, boolean canManageAll,
                                        String courseId, String moduleId, String lessonId, MultipartFile file) {
        Course course = getCourseForCompany(companyId, courseId);
        verifyInstructorAccess(course, callerUserId, canManageAll);
        Course.CourseModule module = findModule(course, moduleId);
        Course.Lesson lesson = findLesson(module, lessonId);

        LessonStorageService.StoredVideo stored = lessonStorageService.storeVideo(companyId, courseId, lessonId, file);
        lesson.setType(LessonType.VIDEO);
        lesson.setVideoUrl(stored.videoUrl());
        lesson.setContentType(stored.contentType());
        lesson.setFileSizeBytes(stored.fileSizeBytes());
        course.setUpdatedAt(LocalDateTime.now());
        courseRepository.save(course);
        return toLessonDto(lesson);
    }

    @Override
    public List<LessonDto> getLessons(Long companyId, String courseId, String moduleId, boolean includeUnpublished) {
        Course course = getCourseForCompany(companyId, courseId);
        if (!includeUnpublished && course.getStatus() != CourseStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Course not found with id: " + courseId);
        }
        Course.CourseModule module = findModule(course, moduleId);
        return module.getLessons() == null ? List.of() : module.getLessons().stream().map(this::toLessonDto).toList();
    }

    @Override
    public LessonDto getLesson(Long companyId, String courseId, String moduleId, String lessonId, boolean includeUnpublished) {
        Course course = getCourseForCompany(companyId, courseId);
        if (!includeUnpublished && course.getStatus() != CourseStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Course not found with id: " + courseId);
        }
        Course.CourseModule module = findModule(course, moduleId);
        return toLessonDto(findLesson(module, lessonId));
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public LessonDto updateLesson(Long companyId, String callerUserId, boolean canManageAll,
                                  String courseId, String moduleId, String lessonId, UpsertLessonRequest request) {
        Course course = getCourseForCompany(companyId, courseId);
        verifyInstructorAccess(course, callerUserId, canManageAll);
        Course.CourseModule module = findModule(course, moduleId);
        Course.Lesson lesson = findLesson(module, lessonId);

        validateLessonContent(request.type(), request.textContent(), request.videoUrl());

        lesson.setTitle(request.title().trim());
        lesson.setType(request.type());
        lesson.setDurationMinutes(request.durationMinutes());
        lesson.setPreview(request.preview());
        lesson.setTextContent(request.textContent());
        if (StringUtils.hasText(request.videoUrl())) {
            lesson.setVideoUrl(request.videoUrl());
        }
        if (request.type() == LessonType.TEXT) {
            lesson.setContentType("text/markdown");
        }
        course.setUpdatedAt(LocalDateTime.now());
        courseRepository.save(course);
        return toLessonDto(lesson);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "courses:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "courses:published", allEntries = true),
            @CacheEvict(cacheNames = "courses:byId", allEntries = true)
    })
    public void deleteLesson(Long companyId, String callerUserId, boolean canManageAll,
                             String courseId, String moduleId, String lessonId) {
        Course course = getCourseForCompany(companyId, courseId);
        verifyInstructorAccess(course, callerUserId, canManageAll);
        Course.CourseModule module = findModule(course, moduleId);
        Course.Lesson lesson = findLesson(module, lessonId);
        module.getLessons().remove(lesson);
        course.setUpdatedAt(LocalDateTime.now());
        courseRepository.save(course);
    }

    private void validateLessonContent(LessonType type, String textContent, String videoUrl) {
        if (type == LessonType.TEXT && !StringUtils.hasText(textContent)) {
            throw new IllegalArgumentException("Text content is required for TEXT lessons.");
        }
    }

    private Course.CourseModule findModule(Course course, String moduleId) {
        if (course.getModules() == null) {
            throw new ResourceNotFoundException("Module not found with id: " + moduleId);
        }
        return course.getModules().stream()
                .filter(m -> m.getModuleId().equals(moduleId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Module not found with id: " + moduleId));
    }

    private Course.Lesson findLesson(Course.CourseModule module, String lessonId) {
        if (module.getLessons() == null) {
            throw new ResourceNotFoundException("Lesson not found with id: " + lessonId);
        }
        return module.getLessons().stream()
                .filter(l -> l.getLessonId().equals(lessonId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found with id: " + lessonId));
    }

    private void verifyInstructorAccess(Course course, String callerUserId, boolean canManageAll) {
        if (canManageAll) {
            return;
        }
        Set<String> instructors = course.getInstructorIds();
        if (instructors == null || instructors.isEmpty()
                || callerUserId == null || !instructors.contains(callerUserId)) {
            throw new AccessDeniedException("Access denied: you are not an assigned instructor for this course.");
        }
    }

    private Course getCourseForCompany(Long companyId, String courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
        if (!Objects.equals(course.getCompanyId(), companyId)) {
            throw new AccessDeniedException("Access denied: course belongs to a different company.");
        }
        return course;
    }

    private List<Course.CourseModule> toModules(List<CourseModuleDto> moduleDtos) {
        if (moduleDtos == null) {
            return Collections.emptyList();
        }
        return moduleDtos.stream()
                .map(m -> Course.CourseModule.builder()
                        .moduleId(m.moduleId())
                        .title(m.title())
                        .orderIndex(m.orderIndex())
                        .lessons(m.lessons() == null ? new ArrayList<>() : new ArrayList<>(m.lessons().stream()
                                .map(l -> Course.Lesson.builder()
                                        .lessonId(l.lessonId())
                                        .title(l.title())
                                        .type(l.type())
                                        .durationMinutes(l.durationMinutes())
                                        .preview(l.preview())
                                        .textContent(l.textContent())
                                        .videoUrl(l.videoUrl())
                                        .contentType(l.contentType())
                                        .fileSizeBytes(l.fileSizeBytes())
                                        .build())
                                .toList()))
                        .build())
                .toList();
    }

    private LessonDto toLessonDto(Course.Lesson l) {
        return new LessonDto(
                l.getLessonId(),
                l.getTitle(),
                l.getType(),
                l.getDurationMinutes(),
                l.isPreview(),
                l.getTextContent(),
                l.getVideoUrl(),
                l.getContentType(),
                l.getFileSizeBytes()
        );
    }

    private CourseDto toDto(Course course) {
        List<CourseModuleDto> moduleDtos = course.getModules() == null ? List.of() : course.getModules().stream()
                .map(m -> new CourseModuleDto(
                        m.getModuleId(),
                        m.getTitle(),
                        m.getOrderIndex(),
                        m.getLessons() == null ? List.of() : m.getLessons().stream()
                                .map(this::toLessonDto)
                                .toList()))
                .toList();

        return new CourseDto(
                course.getCourseId(),
                course.getCompanyId(),
                course.getName(),
                course.getDescription(),
                course.getPrice(),
                course.getSubscriptionPackage(),
                course.getStatus() != null ? course.getStatus() : CourseStatus.PUBLISHED,
                course.getCategory(),
                course.getTargetGroup(),
                course.getTags() != null ? List.copyOf(course.getTags()) : List.of(),
                course.getBatchIds() != null ? Set.copyOf(course.getBatchIds()) : Set.of(),
                course.getInstructorIds() != null ? Set.copyOf(course.getInstructorIds()) : Set.of(),
                moduleDtos,
                course.getCreatedAt(),
                course.getUpdatedAt()
        );
    }
}
