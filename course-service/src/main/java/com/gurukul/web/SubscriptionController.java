package com.gurukul.web;

import com.gurukul.dto.BulkAssignRequest;
import com.gurukul.dto.CourseAccessResponse;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.PackagePlanDto;
import com.gurukul.dto.PurchaseOrderDto;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionDto;
import com.gurukul.dto.UpsertPackagePlanRequest;
import com.gurukul.security.UserContext;
import com.gurukul.subscription.SubscriptionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for company-scoped package plans, subscriptions, bulk licensing, and order history.
 */
@RestController
@RequestMapping("/api/v1/subscriptions")
@RequiredArgsConstructor
@Validated
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    @PutMapping("/plans")
    @PreAuthorize("hasRole('ASSOCIATE')")
    public ResponseEntity<PackagePlanDto> upsertPackagePlan(
            Authentication authentication,
            @Valid @RequestBody UpsertPackagePlanRequest request) {
        return ResponseEntity.ok(subscriptionService.upsertPackagePlan(
                UserContext.requireCompanyId(authentication), request));
    }

    @GetMapping("/plans")
    public ResponseEntity<List<PackagePlanDto>> getPackagePlans(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.getCompanyPackagePlans(
                UserContext.requireCompanyId(authentication)));
    }

    @PostMapping("/bulk-assign")
    @PreAuthorize("hasRole('ASSOCIATE')")
    public ResponseEntity<List<SubscriptionDto>> bulkAssign(
            Authentication authentication,
            @Valid @RequestBody BulkAssignRequest request) {
        return ResponseEntity.ok(subscriptionService.bulkAssign(
                UserContext.requireCompanyId(authentication), request));
    }

    @PostMapping("/packages")
    public ResponseEntity<SubscriptionDto> subscribeToPackage(
            Authentication authentication,
            @Valid @RequestBody SubscribePackageRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.subscribeToPackage(
                        UserContext.extractUserId(authentication),
                        UserContext.requireCompanyId(authentication),
                        request));
    }

    @PostMapping("/courses/{courseId}")
    public ResponseEntity<SubscriptionDto> purchaseCourse(
            Authentication authentication,
            @PathVariable String courseId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.purchaseCourse(
                        UserContext.extractUserId(authentication),
                        UserContext.requireCompanyId(authentication),
                        courseId));
    }

    @DeleteMapping("/packages")
    public ResponseEntity<SubscriptionDto> cancelPackage(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.cancelPackage(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication)));
    }

    @GetMapping("/me")
    public ResponseEntity<SubscriptionDto> getMySubscription(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.getMySubscription(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication)));
    }

    @GetMapping("/me/courses")
    public ResponseEntity<List<CourseDto>> getAccessibleCourses(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.getAccessibleCourses(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication)));
    }

    @GetMapping("/me/courses/{courseId}/access")
    public ResponseEntity<CourseAccessResponse> checkCourseAccess(
            Authentication authentication,
            @PathVariable String courseId) {
        boolean hasAccess = subscriptionService.hasAccessToCourse(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication),
                courseId);
        return ResponseEntity.ok(new CourseAccessResponse(courseId, hasAccess));
    }

    @GetMapping("/me/orders")
    public ResponseEntity<List<PurchaseOrderDto>> getMyOrders(Authentication authentication) {
        return ResponseEntity.ok(subscriptionService.getMyOrders(
                UserContext.extractUserId(authentication),
                UserContext.requireCompanyId(authentication)));
    }
}
