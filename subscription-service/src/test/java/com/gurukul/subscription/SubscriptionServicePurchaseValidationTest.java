package com.gurukul.subscription;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.client.CourseClient;
import com.gurukul.dto.CreateProductRequest;
import com.gurukul.dto.EnrollCompanyProductRequest;
import com.gurukul.dto.StudentPurchaseItemRequest;
import com.gurukul.dto.StudentSubscriptionDto;
import com.gurukul.product.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DisplayName("Subscription Purchase Authoritative Price & Course Status Validation Tests")
class SubscriptionServicePurchaseValidationTest {

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private ProductService productService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @MockitoBean
    private CourseClient courseClient;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("products");
        mongoTemplate.dropCollection("company_subscriptions");
        mongoTemplate.dropCollection("student_subscriptions");
        mongoTemplate.dropCollection("purchase_orders");

        productService.create(new CreateProductRequest(
                "COURSE", "Course Platform", "Manage and sell courses", new BigDecimal("199.00"), true));
        subscriptionService.enrollCompanyProduct(2L, "admin-2", new EnrollCompanyProductRequest("COURSE", 30));
    }

    @Test
    @DisplayName("Should reject unpublished courses, underpayment, and price mismatches, and accept exact published price")
    void shouldValidateCourseStatusAndAuthoritativePrice() {
        when(courseClient.getCourseSummary("draft-course"))
                .thenReturn(new CourseClient.CourseSummary("draft-course", 2L, "DRAFT", new BigDecimal("49.00"), "NONE"));

        assertThatThrownBy(() -> subscriptionService.purchaseStudentItem(
                "stu-1", 2L, new StudentPurchaseItemRequest("COURSE", "draft-course", new BigDecimal("49.00"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not published");

        when(courseClient.getCourseSummary("pub-course"))
                .thenReturn(new CourseClient.CourseSummary("pub-course", 2L, "PUBLISHED", new BigDecimal("49.00"), "NONE"));

        // Underpayment rejected
        assertThatThrownBy(() -> subscriptionService.purchaseStudentItem(
                "stu-1", 2L, new StudentPurchaseItemRequest("COURSE", "pub-course", new BigDecimal("10.00"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mismatch");

        // Overpayment / mismatch rejected
        assertThatThrownBy(() -> subscriptionService.purchaseStudentItem(
                "stu-1", 2L, new StudentPurchaseItemRequest("COURSE", "pub-course", new BigDecimal("99.00"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mismatch");

        // Exact authoritative price succeeds
        StudentSubscriptionDto sub = subscriptionService.purchaseStudentItem(
                "stu-1", 2L, new StudentPurchaseItemRequest("COURSE", "pub-course", new BigDecimal("49.00")));
        assertThat(sub.purchasedItemIds()).containsExactly("pub-course");
    }
}
