package com.gurukul.subscription;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.SubscriptionStatus;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DisplayName("Subscription Service Integration Tests")
class SubscriptionServiceTest {

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private SubscriptionRepository subscriptionRepository;

    @Autowired
    private CourseService courseService;

    private CourseDto silverCourse;
    private CourseDto goldCourse;
    private CourseDto platinumCourse;
    private CourseDto standaloneCourse;

    @BeforeEach
    void setUp() {
        subscriptionRepository.deleteAll();
        courseService.findAll().forEach(c -> courseService.delete(c.courseId()));

        silverCourse = courseService.create(new CreateCourseRequest("Silver Course", "Tier 1", new BigDecimal("19.00"), SubscriptionPackage.SILVER));
        goldCourse = courseService.create(new CreateCourseRequest("Gold Course", "Tier 2", new BigDecimal("39.00"), SubscriptionPackage.GOLD));
        platinumCourse = courseService.create(new CreateCourseRequest("Platinum Course", "Tier 3", new BigDecimal("79.00"), SubscriptionPackage.PLATINUM));
        standaloneCourse = courseService.create(new CreateCourseRequest("Standalone Course", "Independent", new BigDecimal("29.00"), SubscriptionPackage.NONE));
    }

    @Test
    @DisplayName("Should grant access to package courses by tier and exclude NONE standalone courses")
    void shouldGrantPackageCoursesByTier() {
        String userId = "student-1";

        subscriptionService.subscribeToPackage(userId, new SubscribePackageRequest(SubscriptionPackage.GOLD, 30));

        List<CourseDto> accessible = subscriptionService.getAccessibleCourses(userId);
        assertThat(accessible)
                .extracting(CourseDto::courseId)
                .containsExactlyInAnyOrder(silverCourse.courseId(), goldCourse.courseId());

        assertThat(subscriptionService.hasAccessToCourse(userId, silverCourse.courseId())).isTrue();
        assertThat(subscriptionService.hasAccessToCourse(userId, goldCourse.courseId())).isTrue();
        assertThat(subscriptionService.hasAccessToCourse(userId, platinumCourse.courseId())).isFalse();
        assertThat(subscriptionService.hasAccessToCourse(userId, standaloneCourse.courseId())).isFalse();
    }

    @Test
    @DisplayName("Should allow purchasing standalone course and retain it even if package is cancelled")
    void shouldPurchaseStandaloneCourseAndRetainAfterPackageCancel() {
        String userId = "student-2";

        subscriptionService.subscribeToPackage(userId, new SubscribePackageRequest(SubscriptionPackage.SILVER, 30));
        SubscriptionDto afterPurchase = subscriptionService.purchaseCourse(userId, standaloneCourse.courseId());

        assertThat(afterPurchase.purchasedCourseIds()).containsExactly(standaloneCourse.courseId());
        assertThat(subscriptionService.getAccessibleCourses(userId))
                .extracting(CourseDto::courseId)
                .containsExactlyInAnyOrder(silverCourse.courseId(), standaloneCourse.courseId());

        SubscriptionDto cancelled = subscriptionService.cancelPackage(userId);
        assertThat(cancelled.status()).isEqualTo(SubscriptionStatus.CANCELLED);

        // Standalone purchase remains accessible; package course does not
        assertThat(subscriptionService.hasAccessToCourse(userId, standaloneCourse.courseId())).isTrue();
        assertThat(subscriptionService.hasAccessToCourse(userId, silverCourse.courseId())).isFalse();
    }

    @Test
    @DisplayName("Should reject subscribing to NONE package, duplicate course purchase, or unknown course")
    void shouldValidateSubscriptionRequests() {
        String userId = "student-3";

        assertThatThrownBy(() -> subscriptionService.subscribeToPackage(userId, new SubscribePackageRequest(SubscriptionPackage.NONE, 30)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> subscriptionService.purchaseCourse(userId, "non-existent-id"))
                .isInstanceOf(ResourceNotFoundException.class);

        subscriptionService.purchaseCourse(userId, standaloneCourse.courseId());
        assertThatThrownBy(() -> subscriptionService.purchaseCourse(userId, standaloneCourse.courseId()))
                .isInstanceOf(DuplicateResourceException.class);
    }
}
