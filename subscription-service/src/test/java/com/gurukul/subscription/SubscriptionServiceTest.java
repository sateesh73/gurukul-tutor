package com.gurukul.subscription;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.dto.CompanySubscriptionDto;
import com.gurukul.dto.CreateProductRequest;
import com.gurukul.dto.EnrollCompanyProductRequest;
import com.gurukul.dto.PurchaseOrderDto;
import com.gurukul.dto.StudentPurchaseItemRequest;
import com.gurukul.dto.StudentSubscribePackageRequest;
import com.gurukul.dto.StudentSubscriptionDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.SubscriptionStatus;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import com.gurukul.product.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DisplayName("Subscription Service Integration Tests")
class SubscriptionServiceTest {

    private static final Long COMPANY_2 = 2L;

    @Autowired
    private ProductService productService;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private CompanySubscriptionRepository companySubRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("products");
        mongoTemplate.dropCollection("company_subscriptions");
        mongoTemplate.dropCollection("student_subscriptions");
        mongoTemplate.dropCollection("purchase_orders");

        productService.create(new CreateProductRequest(
                "COURSE", "Course Platform", "Manage and sell courses", new BigDecimal("199.00"), true));
    }

    @Test
    @DisplayName("Should enforce company product enrollment before student subscription, support tiers, purchases, cancel, and orders")
    void shouldCoverFullSubscriptionLifecycle() {
        // Student blocked before company enrolls
        assertThatThrownBy(() -> subscriptionService.subscribeStudentPackage(
                "student-1", COMPANY_2,
                new StudentSubscribePackageRequest("COURSE", SubscriptionPackage.GOLD, 30)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> subscriptionService.purchaseStudentItem(
                "student-1", COMPANY_2,
                new StudentPurchaseItemRequest("COURSE", "c-1", new BigDecimal("10.00"))))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(subscriptionService.hasStudentItemAccess("student-1", COMPANY_2, "COURSE", "c-1", SubscriptionPackage.SILVER)).isFalse();

        // Company enrolls with default duration (null)
        CompanySubscriptionDto compSub = subscriptionService.enrollCompanyProduct(
                COMPANY_2, "admin-2", new EnrollCompanyProductRequest("COURSE", null));
        assertThat(compSub.status()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(subscriptionService.isCompanyProductActive(COMPANY_2, "COURSE")).isTrue();
        assertThat(subscriptionService.getCompanySubscriptions(COMPANY_2)).hasSize(1);

        // Student subscribes to GOLD package (null duration)
        StudentSubscriptionDto studentSub = subscriptionService.subscribeStudentPackage(
                "student-1", COMPANY_2,
                new StudentSubscribePackageRequest("COURSE", SubscriptionPackage.GOLD, null));
        assertThat(studentSub.activePackage()).isEqualTo(SubscriptionPackage.GOLD);
        assertThat(subscriptionService.getStudentSubscriptions("student-1", COMPANY_2)).hasSize(1);

        // Package access checks
        assertThat(subscriptionService.hasStudentItemAccess("student-1", COMPANY_2, "COURSE", "c-silver", SubscriptionPackage.SILVER)).isTrue();
        assertThat(subscriptionService.hasStudentItemAccess("student-1", COMPANY_2, "COURSE", "c-plat", SubscriptionPackage.PLATINUM)).isFalse();
        assertThat(subscriptionService.hasStudentItemAccess("student-1", COMPANY_2, "COURSE", "c-none", SubscriptionPackage.NONE)).isFalse();
        assertThat(subscriptionService.hasStudentItemAccess("unknown-stu", COMPANY_2, "COURSE", "c-silver", SubscriptionPackage.SILVER)).isFalse();

        // Invalid package NONE
        assertThatThrownBy(() -> subscriptionService.subscribeStudentPackage(
                "student-1", COMPANY_2,
                new StudentSubscribePackageRequest("COURSE", SubscriptionPackage.NONE, 30)))
                .isInstanceOf(IllegalArgumentException.class);

        // Purchase standalone item & duplicate rejection
        subscriptionService.purchaseStudentItem("student-1", COMPANY_2,
                new StudentPurchaseItemRequest("COURSE", "c-none", new BigDecimal("29.00")));
        assertThat(subscriptionService.hasStudentItemAccess("student-1", COMPANY_2, "COURSE", "c-none", SubscriptionPackage.NONE)).isTrue();
        assertThatThrownBy(() -> subscriptionService.purchaseStudentItem(
                "student-1", COMPANY_2,
                new StudentPurchaseItemRequest("COURSE", "c-none", new BigDecimal("29.00"))))
                .isInstanceOf(DuplicateResourceException.class);

        // Cancel student package -> standalone item retained, package course revoked
        StudentSubscriptionDto cancelledStu = subscriptionService.cancelStudentPackage("student-1", COMPANY_2, "COURSE");
        assertThat(cancelledStu.status()).isEqualTo(SubscriptionStatus.CANCELLED);
        assertThat(subscriptionService.hasStudentItemAccess("student-1", COMPANY_2, "COURSE", "c-none", SubscriptionPackage.NONE)).isTrue();
        assertThat(subscriptionService.hasStudentItemAccess("student-1", COMPANY_2, "COURSE", "c-silver", SubscriptionPackage.SILVER)).isFalse();

        // Cancel already cancelled / missing student package
        assertThatThrownBy(() -> subscriptionService.cancelStudentPackage("student-1", COMPANY_2, "COURSE"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> subscriptionService.cancelStudentPackage("no-such-user", COMPANY_2, "COURSE"))
                .isInstanceOf(ResourceNotFoundException.class);

        // Order history
        List<PurchaseOrderDto> orders = subscriptionService.getMyOrders("student-1", COMPANY_2);
        assertThat(orders).hasSize(2);

        // Cancel company subscription & missing company subscription
        CompanySubscriptionDto cancelledComp = subscriptionService.cancelCompanyProduct(COMPANY_2, "COURSE");
        assertThat(cancelledComp.status()).isEqualTo(SubscriptionStatus.CANCELLED);
        assertThat(subscriptionService.isCompanyProductActive(COMPANY_2, "COURSE")).isFalse();
        assertThatThrownBy(() -> subscriptionService.cancelCompanyProduct(999L, "COURSE"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Expired company subscription should block access")
    void shouldRejectExpiredCompanySubscription() {
        companySubRepository.save(CompanySubscription.builder()
                .companyId(COMPANY_2)
                .productCode("COURSE")
                .status(SubscriptionStatus.ACTIVE)
                .startDate(LocalDateTime.now().minusDays(40))
                .endDate(LocalDateTime.now().minusDays(1))
                .build());

        assertThat(subscriptionService.isCompanyProductActive(COMPANY_2, "COURSE")).isFalse();
    }

    @Test
    @DisplayName("cancelAllByCompany should cancel both active CompanySubscriptions and active StudentSubscriptions")
    void shouldCancelBothCompanyAndStudentSubscriptionsForCompany() {
        subscriptionService.enrollCompanyProduct(COMPANY_2, "admin-2", new EnrollCompanyProductRequest("COURSE", 30));
        subscriptionService.subscribeStudentPackage("student-1", COMPANY_2,
                new StudentSubscribePackageRequest("COURSE", SubscriptionPackage.GOLD, 30));
        subscriptionService.subscribeStudentPackage("student-2", COMPANY_2,
                new StudentSubscribePackageRequest("COURSE", SubscriptionPackage.SILVER, 30));

        int cancelled = subscriptionService.cancelAllByCompany(COMPANY_2);

        assertThat(cancelled).isEqualTo(3);
        assertThat(subscriptionService.getCompanySubscriptions(COMPANY_2))
                .allMatch(s -> s.status() == SubscriptionStatus.CANCELLED);
        assertThat(subscriptionService.getStudentSubscriptions("student-1", COMPANY_2))
                .allMatch(s -> s.status() == SubscriptionStatus.CANCELLED);
        assertThat(subscriptionService.getStudentSubscriptions("student-2", COMPANY_2))
                .allMatch(s -> s.status() == SubscriptionStatus.CANCELLED);
    }
}
