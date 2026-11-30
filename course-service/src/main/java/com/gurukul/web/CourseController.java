package com.gurukul.web;

import com.gurukul.client.SubscriptionClient;
import com.gurukul.course.CourseService;
import com.gurukul.course.MediaUrlSigner;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.LessonContentDto;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.events.CourseEventPublisher;
import com.gurukul.exception.ResourceNotFoundException;
import com.gurukul.security.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;

/**
 * REST controller for company-scoped Course CRUD, curriculum, batch, and instructor-scoped operations.
 */
@RestController
@RequestMapping("/api/v1/courses")
@RequiredArgsConstructor
@Validated
public class CourseController {

    private final CourseService courseService;
    private final SubscriptionClient subscriptionClient;
    private final CourseEventPublisher courseEventPublisher;
    private final MediaUrlSigner mediaUrlSigner;

    @PostMapping
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<CourseDto> create(
            Authentication authentication,
            @Valid @RequestBody CreateCourseRequest request) {
        subscriptionClient.requireCompanyCourseProductActive();
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        CourseDto created = courseService.create(companyId, userId, request);
        return ResponseEntity.created(URI.create("/api/v1/courses/" + created.courseId()))
                .body(created);
    }

    @GetMapping
    public ResponseEntity<List<CourseDto>> findAll(
            Authentication authentication,
            @RequestParam(required = false) SubscriptionPackage subscriptionPackage,
            @RequestParam(required = false) String batchId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        boolean isStaff = UserContext.hasStaffRole(authentication);
        if (batchId != null && !batchId.isBlank()) {
            return ResponseEntity.ok(courseService.findByCompanyAndBatchId(companyId, batchId, isStaff));
        }
        if (subscriptionPackage != null) {
            return ResponseEntity.ok(courseService.findByCompanyAndSubscriptionPackage(companyId, subscriptionPackage, isStaff));
        }
        return ResponseEntity.ok(isStaff
                ? courseService.findAllByCompany(companyId)
                : courseService.findPublishedByCompany(companyId));
    }

    @GetMapping("/page")
    public ResponseEntity<Page<CourseDto>> findAllPaged(
            Authentication authentication,
            @PageableDefault(size = 20) Pageable pageable) {
        Long companyId = UserContext.requireCompanyId(authentication);
        boolean isStaff = UserContext.hasStaffRole(authentication);
        return ResponseEntity.ok(isStaff
                ? courseService.findAllByCompany(companyId, pageable)
                : courseService.findPublishedByCompany(companyId, pageable));
    }

    @GetMapping("/{courseId}")
    public ResponseEntity<CourseDto> findById(
            Authentication authentication,
            @PathVariable String courseId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        boolean isStaff = UserContext.hasStaffRole(authentication);
        return ResponseEntity.ok(courseService.findById(companyId, courseId, isStaff));
    }

    @PutMapping("/{courseId}")
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<CourseDto> update(
            Authentication authentication,
            @PathVariable String courseId,
            @Valid @RequestBody CreateCourseRequest request) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        boolean canManageAll = UserContext.isAdminOrAssociate(authentication);
        return ResponseEntity.ok(courseService.update(companyId, courseId, userId, canManageAll, request));
    }

    @PatchMapping("/{courseId}/status")
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<CourseDto> updateStatus(
            Authentication authentication,
            @PathVariable String courseId,
            @RequestParam CourseStatus status) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        boolean canManageAll = UserContext.isAdminOrAssociate(authentication);
        return ResponseEntity.ok(courseService.updateStatus(companyId, courseId, userId, canManageAll, status));
    }

    @DeleteMapping("/{courseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('TEACHER')")
    public void delete(
            Authentication authentication,
            @PathVariable String courseId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        boolean canManageAll = UserContext.isAdminOrAssociate(authentication);
        courseService.delete(companyId, courseId, userId, canManageAll);
        courseEventPublisher.publishCourseDeleted(companyId, courseId);
    }

    @GetMapping("/{courseId}/lessons/{lessonId}/content")
    public ResponseEntity<LessonContentDto> getLessonContent(
            Authentication authentication,
            @PathVariable String courseId,
            @PathVariable String lessonId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        boolean isStaff = UserContext.hasStaffRole(authentication);

        CourseDto course = courseService.findById(companyId, courseId, isStaff);
        LessonDto lesson = findLesson(course, lessonId);
        if (!isStaff && !lesson.preview()) {
            subscriptionClient.requireStudentCourseAccess(courseId, course.subscriptionPackage());
        }

        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(15);
        String rawUrl = lesson.videoUrl();
        String accessUrl;
        if (StringUtils.hasText(rawUrl)) {
            accessUrl = rawUrl.startsWith("/media/") ? mediaUrlSigner.sign(rawUrl) : rawUrl;
        } else {
            accessUrl = mediaUrlSigner.sign("/media/" + companyId + "/" + courseId + "/" + lessonId);
        }

        return ResponseEntity.ok(new LessonContentDto(
                courseId, lessonId, lesson.title(), lesson.type(), lesson.preview(),
                lesson.textContent(), accessUrl, expiresAt));
    }

    private LessonDto findLesson(CourseDto course, String lessonId) {
        if (course.modules() != null) {
            for (CourseModuleDto module : course.modules()) {
                if (module.lessons() != null) {
                    for (LessonDto lesson : module.lessons()) {
                        if (lesson.lessonId().equals(lessonId)) {
                            return lesson;
                        }
                    }
                }
            }
        }
        throw new ResourceNotFoundException("Lesson not found in course: " + lessonId);
    }
}
