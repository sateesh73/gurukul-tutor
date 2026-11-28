package com.gurukul.web;

import com.gurukul.dto.CourseAccessResponse;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionDto;
import com.gurukul.security.UserContext;
import com.gurukul.subscription.SubscriptionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for managing user package subscriptions and individual course purchases.
 */
@RestController
@RequestMapping("/api/v1/subscriptions")
@RequiredArgsConstructor
@Validated
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    @PostMapping("/packages")
    public ResponseEntity<SubscriptionDto> subscribeToPackage(
            Authentication authentication,
            @Valid @RequestBody SubscribePackageRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.subscribeToPackage(UserContext.extractUserId(authentication), request));
    }

    @PostMapping("/courses/{courseId}")
    public ResponseEntity<SubscriptionDto> purchaseCourse(
            Authentication authentication,
            @PathVariable String courseId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.purchaseCourse(UserContext.extractUserId(authentication), courseId));
    }

    @DeleteMapping("/packages")
    public ResponseEntity<SubscriptionDto> cancelPackage(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.cancelPackage(UserContext.extractUserId(authentication)));
    }

    @GetMapping("/me")
    public ResponseEntity<SubscriptionDto> getMySubscription(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.getMySubscription(UserContext.extractUserId(authentication)));
    }

    @GetMapping("/me/courses")
    public ResponseEntity<List<CourseDto>> getAccessibleCourses(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.getAccessibleCourses(UserContext.extractUserId(authentication)));
    }

    @GetMapping("/me/courses/{courseId}/access")
    public ResponseEntity<CourseAccessResponse> checkCourseAccess(
            Authentication authentication,
            @PathVariable String courseId) {
        boolean hasAccess = subscriptionService.hasAccessToCourse(UserContext.extractUserId(authentication), courseId);
        return ResponseEntity.ok(new CourseAccessResponse(courseId, hasAccess));
    }
}
