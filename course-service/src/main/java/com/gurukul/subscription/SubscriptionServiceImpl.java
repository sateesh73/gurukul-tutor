package com.gurukul.subscription;

import com.gurukul.course.CourseService;
import com.gurukul.dto.BulkAssignRequest;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.PackagePlanDto;
import com.gurukul.dto.PurchaseOrderDto;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.SubscriptionStatus;
import com.gurukul.dto.UpsertPackagePlanRequest;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Service implementation managing company-scoped package subscriptions, plans, bulk licensing, and order audit trail.
 * Package-protected within the subscription feature package.
 */
@Service
@RequiredArgsConstructor
class SubscriptionServiceImpl implements SubscriptionService {

    private static final int DEFAULT_DURATION_DAYS = 30;

    private final SubscriptionRepository subscriptionRepository;
    private final PackagePlanRepository packagePlanRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final CourseService courseService;

    @Override
    public SubscriptionDto subscribeToPackage(String userId, Long companyId, SubscribePackageRequest request) {
        if (request.subscriptionPackage() == SubscriptionPackage.NONE) {
            throw new IllegalArgumentException("Cannot subscribe to package NONE; purchase individual courses instead.");
        }

        Optional<PackagePlan> planOpt = packagePlanRepository
                .findByCompanyIdAndSubscriptionPackage(companyId, request.subscriptionPackage())
                .filter(PackagePlan::isActive);

        int durationDays = request.durationDays() != null
                ? request.durationDays()
                : planOpt.map(PackagePlan::getDurationDays).orElse(DEFAULT_DURATION_DAYS);
        BigDecimal price = planOpt.map(PackagePlan::getPrice).orElse(BigDecimal.ZERO);

        LocalDateTime now = LocalDateTime.now();
        Subscription subscription = findOrCreateSubscription(userId, companyId, now);
        subscription.setActivePackage(request.subscriptionPackage());
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setPackageStartDate(now);
        subscription.setPackageEndDate(now.plusDays(durationDays));
        subscription.setUpdatedAt(now);

        Subscription saved = subscriptionRepository.save(subscription);
        recordOrder(userId, companyId, "PACKAGE", request.subscriptionPackage().name(), price, now);
        return toDto(saved);
    }

    @Override
    public SubscriptionDto purchaseCourse(String userId, Long companyId, String courseId) {
        CourseDto course = courseService.findById(companyId, courseId, false);

        LocalDateTime now = LocalDateTime.now();
        Subscription subscription = findOrCreateSubscription(userId, companyId, now);

        if (subscription.getPurchasedCourseIds() == null) {
            subscription.setPurchasedCourseIds(new LinkedHashSet<>());
        }
        if (subscription.getPurchasedCourseIds().contains(courseId)) {
            throw new DuplicateResourceException("Course already purchased: " + courseId);
        }

        subscription.getPurchasedCourseIds().add(courseId);
        subscription.setUpdatedAt(now);

        Subscription saved = subscriptionRepository.save(subscription);
        recordOrder(userId, companyId, "COURSE", courseId, course.price(), now);
        return toDto(saved);
    }

    @Override
    public SubscriptionDto cancelPackage(String userId, Long companyId) {
        Subscription subscription = subscriptionRepository.findByUserIdAndCompanyId(userId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("No subscription found for user: " + userId));

        if (subscription.getActivePackage() == SubscriptionPackage.NONE
                || subscription.getStatus() == SubscriptionStatus.CANCELLED) {
            throw new IllegalArgumentException("No active package subscription to cancel.");
        }

        subscription.setStatus(SubscriptionStatus.CANCELLED);
        subscription.setUpdatedAt(LocalDateTime.now());

        return toDto(subscriptionRepository.save(subscription));
    }

    @Override
    public SubscriptionDto getMySubscription(String userId, Long companyId) {
        return subscriptionRepository.findByUserIdAndCompanyId(userId, companyId)
                .map(this::toDto)
                .orElseGet(() -> emptySubscriptionDto(userId, companyId));
    }

    @Override
    public List<CourseDto> getAccessibleCourses(String userId, Long companyId) {
        Optional<Subscription> optionalSub = subscriptionRepository.findByUserIdAndCompanyId(userId, companyId);
        if (optionalSub.isEmpty()) {
            return List.of();
        }

        Subscription subscription = optionalSub.get();
        LocalDateTime now = LocalDateTime.now();
        boolean hasActivePackage = subscription.hasActivePackageAt(now);
        SubscriptionPackage activePkg = hasActivePackage ? subscription.getActivePackage() : SubscriptionPackage.NONE;
        Set<String> purchasedIds = subscription.getPurchasedCourseIds() != null
                ? subscription.getPurchasedCourseIds()
                : Collections.emptySet();

        return courseService.findPublishedByCompany(companyId).stream()
                .filter(course -> purchasedIds.contains(course.courseId())
                        || activePkg.includes(course.subscriptionPackage()))
                .toList();
    }

    @Override
    public boolean hasAccessToCourse(String userId, Long companyId, String courseId) {
        CourseDto course = courseService.findById(companyId, courseId, false);
        if (course.status() != CourseStatus.PUBLISHED) {
            return false;
        }
        Optional<Subscription> optionalSub = subscriptionRepository.findByUserIdAndCompanyId(userId, companyId);
        if (optionalSub.isEmpty()) {
            return false;
        }

        Subscription subscription = optionalSub.get();
        if (subscription.getPurchasedCourseIds() != null
                && subscription.getPurchasedCourseIds().contains(courseId)) {
            return true;
        }

        return subscription.hasActivePackageAt(LocalDateTime.now())
                && subscription.getActivePackage().includes(course.subscriptionPackage());
    }

    @Override
    public PackagePlanDto upsertPackagePlan(Long companyId, UpsertPackagePlanRequest request) {
        if (request.subscriptionPackage() == SubscriptionPackage.NONE) {
            throw new IllegalArgumentException("Cannot configure a package plan for NONE.");
        }
        LocalDateTime now = LocalDateTime.now();
        PackagePlan plan = packagePlanRepository
                .findByCompanyIdAndSubscriptionPackage(companyId, request.subscriptionPackage())
                .orElseGet(() -> PackagePlan.builder()
                        .companyId(companyId)
                        .subscriptionPackage(request.subscriptionPackage())
                        .build());

        plan.setPrice(request.price());
        plan.setDurationDays(request.durationDays());
        plan.setActive(request.active());
        plan.setUpdatedAt(now);

        return toPlanDto(packagePlanRepository.save(plan));
    }

    @Override
    public List<PackagePlanDto> getCompanyPackagePlans(Long companyId) {
        return packagePlanRepository.findByCompanyIdAndActiveTrue(companyId).stream()
                .map(this::toPlanDto)
                .toList();
    }

    @Override
    public List<SubscriptionDto> bulkAssign(Long companyId, BulkAssignRequest request) {
        boolean hasPackage = request.subscriptionPackage() != null && request.subscriptionPackage() != SubscriptionPackage.NONE;
        boolean hasCourse = request.courseId() != null && !request.courseId().isBlank();
        if (!hasPackage && !hasCourse) {
            throw new IllegalArgumentException("Either subscriptionPackage or courseId must be provided.");
        }
        if (hasCourse) {
            courseService.findById(companyId, request.courseId(), false);
        }

        int durationDays = request.durationDays() != null ? request.durationDays() : DEFAULT_DURATION_DAYS;
        LocalDateTime now = LocalDateTime.now();
        List<SubscriptionDto> results = new ArrayList<>();

        for (String userId : request.userIds()) {
            Subscription sub = findOrCreateSubscription(userId, companyId, now);
            if (hasPackage) {
                sub.setActivePackage(request.subscriptionPackage());
                sub.setStatus(SubscriptionStatus.ACTIVE);
                sub.setPackageStartDate(now);
                sub.setPackageEndDate(now.plusDays(durationDays));
            }
            if (hasCourse) {
                if (sub.getPurchasedCourseIds() == null) {
                    sub.setPurchasedCourseIds(new LinkedHashSet<>());
                }
                sub.getPurchasedCourseIds().add(request.courseId());
            }
            sub.setUpdatedAt(now);
            results.add(toDto(subscriptionRepository.save(sub)));
        }
        return results;
    }

    @Override
    public List<PurchaseOrderDto> getMyOrders(String userId, Long companyId) {
        return purchaseOrderRepository.findByUserIdAndCompanyIdOrderByCreatedAtDesc(userId, companyId).stream()
                .map(o -> new PurchaseOrderDto(
                        o.getOrderId(), o.getUserId(), o.getCompanyId(),
                        o.getOrderType(), o.getReferenceId(), o.getAmount(),
                        o.getStatus(), o.getCreatedAt()))
                .toList();
    }

    private void recordOrder(String userId, Long companyId, String orderType, String referenceId,
                             BigDecimal amount, LocalDateTime now) {
        purchaseOrderRepository.save(PurchaseOrder.builder()
                .userId(userId)
                .companyId(companyId)
                .orderType(orderType)
                .referenceId(referenceId)
                .amount(amount != null ? amount : BigDecimal.ZERO)
                .status("COMPLETED")
                .createdAt(now)
                .build());
    }

    private Subscription findOrCreateSubscription(String userId, Long companyId, LocalDateTime now) {
        return subscriptionRepository.findByUserIdAndCompanyId(userId, companyId)
                .orElseGet(() -> Subscription.builder()
                        .userId(userId)
                        .companyId(companyId)
                        .activePackage(SubscriptionPackage.NONE)
                        .status(SubscriptionStatus.ACTIVE)
                        .purchasedCourseIds(new LinkedHashSet<>())
                        .createdAt(now)
                        .updatedAt(now)
                        .build());
    }

    private SubscriptionDto emptySubscriptionDto(String userId, Long companyId) {
        return new SubscriptionDto(
                null, userId, companyId, SubscriptionPackage.NONE, SubscriptionStatus.CANCELLED,
                null, null, Collections.emptySet(), null, null);
    }

    private PackagePlanDto toPlanDto(PackagePlan plan) {
        return new PackagePlanDto(
                plan.getPlanId(), plan.getCompanyId(), plan.getSubscriptionPackage(),
                plan.getPrice(), plan.getDurationDays(), plan.isActive(), plan.getUpdatedAt());
    }

    private SubscriptionDto toDto(Subscription subscription) {
        Set<String> purchased = subscription.getPurchasedCourseIds() != null
                ? Collections.unmodifiableSet(new LinkedHashSet<>(subscription.getPurchasedCourseIds()))
                : Collections.emptySet();
        return new SubscriptionDto(
                subscription.getSubscriptionId(),
                subscription.getUserId(),
                subscription.getCompanyId(),
                subscription.getActivePackage(),
                subscription.getStatus(),
                subscription.getPackageStartDate(),
                subscription.getPackageEndDate(),
                purchased,
                subscription.getCreatedAt(),
                subscription.getUpdatedAt()
        );
    }
}
