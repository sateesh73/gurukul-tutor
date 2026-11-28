package com.gurukul.subscription;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.course.CourseService;
import com.gurukul.dto.BulkAssignRequest;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.PackagePlanDto;
import com.gurukul.dto.PurchaseOrderDto;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.SubscriptionStatus;
import com.gurukul.dto.UpsertPackagePlanRequest;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DisplayName("Subscription Service Integration Tests")
class SubscriptionServiceTest {

    private static final Long COMPANY_1 = 1L;
    private static final Long COMPANY_2 = 2L;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private SubscriptionRepository subscriptionRepository;

    @Autowired
    private CourseService courseService;

    @Autowired
    private MongoTemplate mongoTemplate;

    private CourseDto silverCourse;
    private CourseDto goldCourse;
    private CourseDto platinumCourse;
    private CourseDto standaloneCourse;
    private CourseDto company2GoldCourse;

    @BeforeEach
    void setUp() {
        subscriptionRepository.deleteAll();
        mongoTemplate.dropCollection("courses");
        mongoTemplate.dropCollection("package_plans");
        mongoTemplate.dropCollection("purchase_orders");

        silverCourse = courseService.create(COMPANY_1, new CreateCourseRequest("Silver Course", "Tier 1", new BigDecimal("19.00"), SubscriptionPackage.SILVER));
        goldCourse = courseService.create(COMPANY_1, new CreateCourseRequest("Gold Course", "Tier 2", new BigDecimal("39.00"), SubscriptionPackage.GOLD));
        platinumCourse = courseService.create(COMPANY_1, new CreateCourseRequest("Platinum Course", "Tier 3", new BigDecimal("79.00"), SubscriptionPackage.PLATINUM));
        standaloneCourse = courseService.create(COMPANY_1, new CreateCourseRequest("Standalone Course", "Independent", new BigDecimal("29.00"), SubscriptionPackage.NONE));
        company2GoldCourse = courseService.create(COMPANY_2, new CreateCourseRequest("Company 2 Gold Course", "Other company", new BigDecimal("49.00"), SubscriptionPackage.GOLD));
    }

    @Test
    @DisplayName("Should grant access to package courses within user's company only and exclude NONE standalone courses")
    void shouldGrantPackageCoursesByTierWithinCompany() {
        String userId = "student-1";

        subscriptionService.subscribeToPackage(userId, COMPANY_1, new SubscribePackageRequest(SubscriptionPackage.GOLD, 30));

        List<CourseDto> accessible = subscriptionService.getAccessibleCourses(userId, COMPANY_1);
        assertThat(accessible)
                .extracting(CourseDto::courseId)
                .containsExactlyInAnyOrder(silverCourse.courseId(), goldCourse.courseId());

        assertThat(subscriptionService.hasAccessToCourse(userId, COMPANY_1, silverCourse.courseId())).isTrue();
        assertThat(subscriptionService.hasAccessToCourse(userId, COMPANY_1, goldCourse.courseId())).isTrue();
        assertThat(subscriptionService.hasAccessToCourse(userId, COMPANY_1, platinumCourse.courseId())).isFalse();
        assertThat(subscriptionService.hasAccessToCourse(userId, COMPANY_1, standaloneCourse.courseId())).isFalse();
        assertThat(subscriptionService.getAccessibleCourses(userId, COMPANY_1))
                .extracting(CourseDto::courseId)
                .doesNotContain(company2GoldCourse.courseId());
    }

    @Test
    @DisplayName("Should forbid purchasing or accessing courses belonging to another company")
    void shouldForbidCrossCompanyPurchaseAndAccess() {
        String company2User = "student-comp2";

        assertThatThrownBy(() -> subscriptionService.purchaseCourse(company2User, COMPANY_2, standaloneCourse.courseId()))
                .isInstanceOf(AccessDeniedException.class);

        assertThatThrownBy(() -> subscriptionService.hasAccessToCourse(company2User, COMPANY_2, goldCourse.courseId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Should allow purchasing standalone course and retain it even if package is cancelled")
    void shouldPurchaseStandaloneCourseAndRetainAfterPackageCancel() {
        String userId = "student-2";

        subscriptionService.subscribeToPackage(userId, COMPANY_1, new SubscribePackageRequest(SubscriptionPackage.SILVER, 30));
        SubscriptionDto afterPurchase = subscriptionService.purchaseCourse(userId, COMPANY_1, standaloneCourse.courseId());

        assertThat(afterPurchase.purchasedCourseIds()).containsExactly(standaloneCourse.courseId());
        assertThat(subscriptionService.getAccessibleCourses(userId, COMPANY_1))
                .extracting(CourseDto::courseId)
                .containsExactlyInAnyOrder(silverCourse.courseId(), standaloneCourse.courseId());

        SubscriptionDto cancelled = subscriptionService.cancelPackage(userId, COMPANY_1);
        assertThat(cancelled.status()).isEqualTo(SubscriptionStatus.CANCELLED);

        assertThat(subscriptionService.hasAccessToCourse(userId, COMPANY_1, standaloneCourse.courseId())).isTrue();
        assertThat(subscriptionService.hasAccessToCourse(userId, COMPANY_1, silverCourse.courseId())).isFalse();
    }

    @Test
    @DisplayName("Should reject subscribing to NONE package, duplicate course purchase, or unknown course")
    void shouldValidateSubscriptionRequests() {
        String userId = "student-3";

        assertThatThrownBy(() -> subscriptionService.subscribeToPackage(userId, COMPANY_1, new SubscribePackageRequest(SubscriptionPackage.NONE, 30)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> subscriptionService.purchaseCourse(userId, COMPANY_1, "non-existent-id"))
                .isInstanceOf(ResourceNotFoundException.class);

        subscriptionService.purchaseCourse(userId, COMPANY_1, standaloneCourse.courseId());
        assertThatThrownBy(() -> subscriptionService.purchaseCourse(userId, COMPANY_1, standaloneCourse.courseId()))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    @DisplayName("Should configure company package plans, record purchase orders, and bulk-assign students")
    void shouldSupportPackagePlansOrdersAndBulkAssign() {
        PackagePlanDto plan = subscriptionService.upsertPackagePlan(
                COMPANY_1, new UpsertPackagePlanRequest(SubscriptionPackage.GOLD, new BigDecimal("99.00"), 90, true));
        assertThat(plan.price()).isEqualByComparingTo("99.00");
        assertThat(plan.durationDays()).isEqualTo(90);
        assertThat(subscriptionService.getCompanyPackagePlans(COMPANY_1)).hasSize(1);

        // Subscribe without explicit durationDays -> uses plan's 90 days and records 99.00 order
        String buyer = "buyer-1";
        subscriptionService.subscribeToPackage(buyer, COMPANY_1, new SubscribePackageRequest(SubscriptionPackage.GOLD, null));
        subscriptionService.purchaseCourse(buyer, COMPANY_1, standaloneCourse.courseId());

        List<PurchaseOrderDto> orders = subscriptionService.getMyOrders(buyer, COMPANY_1);
        assertThat(orders).hasSize(2);
        assertThat(orders).extracting(PurchaseOrderDto::amount)
                .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactlyInAnyOrder(new BigDecimal("99.00"), new BigDecimal("29.00"));

        // Bulk assign SILVER package to a batch of students
        List<SubscriptionDto> bulk = subscriptionService.bulkAssign(
                COMPANY_1, new BulkAssignRequest(List.of("batch-s1", "batch-s2"), SubscriptionPackage.SILVER, null, 180));
        assertThat(bulk).hasSize(2);
        assertThat(subscriptionService.hasAccessToCourse("batch-s1", COMPANY_1, silverCourse.courseId())).isTrue();
        assertThat(subscriptionService.hasAccessToCourse("batch-s2", COMPANY_1, silverCourse.courseId())).isTrue();
    }
}
