package com.gurukul.subscription;

import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.SubscriptionStatus;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Service implementation managing tiered package subscriptions and standalone course purchases.
 * Package-protected within the subscription feature package.
 */
@Service
@RequiredArgsConstructor
class SubscriptionServiceImpl implements SubscriptionService {

    private static final int DEFAULT_DURATION_DAYS = 30;

    private final SubscriptionRepository subscriptionRepository;
    private final CourseService courseService;

    @Override
    public SubscriptionDto subscribeToPackage(String userId, SubscribePackageRequest request) {
        if (request.subscriptionPackage() == SubscriptionPackage.NONE) {
            throw new IllegalArgumentException("Cannot subscribe to package NONE; purchase individual courses instead.");
        }

        int durationDays = request.durationDays() != null ? request.durationDays() : DEFAULT_DURATION_DAYS;
        LocalDateTime now = LocalDateTime.now();

        Subscription subscription = findOrCreateSubscription(userId, now);
        subscription.setActivePackage(request.subscriptionPackage());
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setPackageStartDate(now);
        subscription.setPackageEndDate(now.plusDays(durationDays));
        subscription.setUpdatedAt(now);

        return toDto(subscriptionRepository.save(subscription));
    }

    @Override
    public SubscriptionDto purchaseCourse(String userId, String courseId) {
        // Verify course exists
        courseService.findById(courseId);

        LocalDateTime now = LocalDateTime.now();
        Subscription subscription = findOrCreateSubscription(userId, now);

        if (subscription.getPurchasedCourseIds() == null) {
            subscription.setPurchasedCourseIds(new LinkedHashSet<>());
        }
        if (subscription.getPurchasedCourseIds().contains(courseId)) {
            throw new DuplicateResourceException("Course already purchased: " + courseId);
        }

        subscription.getPurchasedCourseIds().add(courseId);
        subscription.setUpdatedAt(now);

        return toDto(subscriptionRepository.save(subscription));
    }

    @Override
    public SubscriptionDto cancelPackage(String userId) {
        Subscription subscription = subscriptionRepository.findByUserId(userId)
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
    public SubscriptionDto getMySubscription(String userId) {
        return subscriptionRepository.findByUserId(userId)
                .map(this::toDto)
                .orElseGet(() -> emptySubscriptionDto(userId));
    }

    @Override
    public List<CourseDto> getAccessibleCourses(String userId) {
        Optional<Subscription> optionalSub = subscriptionRepository.findByUserId(userId);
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

        return courseService.findAll().stream()
                .filter(course -> purchasedIds.contains(course.courseId())
                        || activePkg.includes(course.subscriptionPackage()))
                .toList();
    }

    @Override
    public boolean hasAccessToCourse(String userId, String courseId) {
        CourseDto course = courseService.findById(courseId);
        Optional<Subscription> optionalSub = subscriptionRepository.findByUserId(userId);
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

    private Subscription findOrCreateSubscription(String userId, LocalDateTime now) {
        return subscriptionRepository.findByUserId(userId)
                .orElseGet(() -> Subscription.builder()
                        .userId(userId)
                        .activePackage(SubscriptionPackage.NONE)
                        .status(SubscriptionStatus.ACTIVE)
                        .purchasedCourseIds(new LinkedHashSet<>())
                        .createdAt(now)
                        .updatedAt(now)
                        .build());
    }

    private SubscriptionDto emptySubscriptionDto(String userId) {
        return new SubscriptionDto(
                null,
                userId,
                SubscriptionPackage.NONE,
                SubscriptionStatus.CANCELLED,
                null,
                null,
                Collections.emptySet(),
                null,
                null
        );
    }

    private SubscriptionDto toDto(Subscription subscription) {
        Set<String> purchased = subscription.getPurchasedCourseIds() != null
                ? Collections.unmodifiableSet(new LinkedHashSet<>(subscription.getPurchasedCourseIds()))
                : Collections.emptySet();
        return new SubscriptionDto(
                subscription.getSubscriptionId(),
                subscription.getUserId(),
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
