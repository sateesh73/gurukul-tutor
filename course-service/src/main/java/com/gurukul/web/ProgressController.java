package com.gurukul.web;

import com.gurukul.dto.EnrollmentProgressDto;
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

    @PostMapping("/courses/{courseId}/lessons/{lessonId}/complete")
    public ResponseEntity<EnrollmentProgressDto> completeLesson(
            Authentication authentication,
            @PathVariable String courseId,
            @PathVariable String lessonId) {
        return ResponseEntity.ok(progressService.completeLesson(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication),
                courseId,
                lessonId));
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
}
