package com.gurukul.course;

import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Service implementation for company-scoped Course CRUD, curriculum, batch, and instructor scoping.
 * Package-protected within the course feature package.
 */
@Service
@RequiredArgsConstructor
class CourseServiceImpl implements CourseService {

    private final CourseRepository courseRepository;

    @Override
    public CourseDto create(Long companyId, CreateCourseRequest request) {
        return create(companyId, null, request);
    }

    @Override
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
    public List<CourseDto> findAllByCompany(Long companyId) {
        return courseRepository.findByCompanyId(companyId).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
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
    public CourseDto update(Long companyId, String courseId, CreateCourseRequest request) {
        return update(companyId, courseId, null, true, request);
    }

    @Override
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
    public CourseDto updateStatus(Long companyId, String courseId, CourseStatus status) {
        return updateStatus(companyId, courseId, null, true, status);
    }

    @Override
    public CourseDto updateStatus(Long companyId, String courseId, String callerUserId, boolean canManageAll, CourseStatus status) {
        Course course = getCourseForCompany(companyId, courseId);
        verifyInstructorAccess(course, callerUserId, canManageAll);
        course.setStatus(status);
        course.setUpdatedAt(LocalDateTime.now());
        return toDto(courseRepository.save(course));
    }

    @Override
    public void delete(Long companyId, String courseId) {
        delete(companyId, courseId, null, true);
    }

    @Override
    public void delete(Long companyId, String courseId, String callerUserId, boolean canManageAll) {
        Course course = getCourseForCompany(companyId, courseId);
        verifyInstructorAccess(course, callerUserId, canManageAll);
        courseRepository.delete(course);
    }

    private void verifyInstructorAccess(Course course, String callerUserId, boolean canManageAll) {
        if (canManageAll) {
            return;
        }
        Set<String> instructors = course.getInstructorIds();
        if (instructors != null && !instructors.isEmpty()
                && (callerUserId == null || !instructors.contains(callerUserId))) {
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
                        .lessons(m.lessons() == null ? List.of() : m.lessons().stream()
                                .map(l -> Course.Lesson.builder()
                                        .lessonId(l.lessonId())
                                        .title(l.title())
                                        .type(l.type())
                                        .durationMinutes(l.durationMinutes())
                                        .preview(l.preview())
                                        .build())
                                .toList())
                        .build())
                .toList();
    }

    private CourseDto toDto(Course course) {
        List<CourseModuleDto> moduleDtos = course.getModules() == null ? List.of() : course.getModules().stream()
                .map(m -> new CourseModuleDto(
                        m.getModuleId(),
                        m.getTitle(),
                        m.getOrderIndex(),
                        m.getLessons() == null ? List.of() : m.getLessons().stream()
                                .map(l -> new LessonDto(
                                        l.getLessonId(),
                                        l.getTitle(),
                                        l.getType(),
                                        l.getDurationMinutes(),
                                        l.isPreview()))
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
