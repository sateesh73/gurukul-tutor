package com.gurukul.web;

import com.gurukul.client.SubscriptionClient;
import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.EnrollmentProgressDto;
import com.gurukul.dto.LessonDto;
import com.gurukul.exception.ResourceNotFoundException;
import com.gurukul.progress.ProgressService;
import com.gurukul.security.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for tracking student lesson progress and certificates.
 */
@RestController
@RequestMapping("/api/v1/progress")
@RequiredArgsConstructor
public class ProgressController {

    private final ProgressService progressService;
    private final CourseService courseService;
    private final SubscriptionClient subscriptionClient;

    @PostMapping("/courses/{courseId}/lessons/{lessonId}/complete")
    public ResponseEntity<EnrollmentProgressDto> completeLesson(
            Authentication authentication,
            @PathVariable String courseId,
            @PathVariable String lessonId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        boolean isStaff = UserContext.hasStaffRole(authentication);

        CourseDto course = courseService.findById(companyId, courseId, isStaff);
        LessonDto lesson = findLesson(course, lessonId);
        if (!isStaff && !lesson.preview()) {
            subscriptionClient.requireStudentCourseAccess(courseId, course.subscriptionPackage());
        }

        return ResponseEntity.ok(progressService.completeLesson(userId, companyId, courseId, lessonId));
    }

    @GetMapping("/courses/{courseId}")
    public ResponseEntity<EnrollmentProgressDto> getCourseProgress(
            Authentication authentication,
            @PathVariable String courseId) {
        return ResponseEntity.ok(progressService.getProgress(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication),
                courseId));
    }

    @GetMapping("/me")
    public ResponseEntity<List<EnrollmentProgressDto>> getMyProgress(Authentication authentication) {
        return ResponseEntity.ok(progressService.getMyProgress(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication)));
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
