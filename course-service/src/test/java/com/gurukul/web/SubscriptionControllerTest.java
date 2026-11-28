package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.UpsertPackagePlanRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@DisplayName("Subscription Controller Integration Tests")
class SubscriptionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CourseService courseService;

    @Autowired
    private MongoTemplate mongoTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private CourseDto goldCourse;
    private CourseDto standaloneCourse;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("courses");
        mongoTemplate.dropCollection("subscriptions");
        mongoTemplate.dropCollection("package_plans");
        mongoTemplate.dropCollection("purchase_orders");
        goldCourse = courseService.create(1L, new CreateCourseRequest("Gold API Course", "Gold tier", new BigDecimal("49.00"), SubscriptionPackage.GOLD));
        standaloneCourse = courseService.create(1L, new CreateCourseRequest("Standalone API Course", "Independent", new BigDecimal("29.00"), SubscriptionPackage.NONE));
    }

    @Test
    @DisplayName("Authenticated student can subscribe to company package, purchase standalone course, and check access")
    void shouldManageUserSubscriptionAndAccess() throws Exception {
        var studentJwt = jwt().jwt(j -> j.subject("sateesh-student").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        mockMvc.perform(post("/api/v1/subscriptions/packages")
                        .with(studentJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubscribePackageRequest(SubscriptionPackage.GOLD, 30))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.companyId").value(1))
                .andExpect(jsonPath("$.activePackage").value("GOLD"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/subscriptions/me/courses/" + standaloneCourse.courseId() + "/access")
                        .with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasAccess").value(false));

        mockMvc.perform(post("/api/v1/subscriptions/courses/" + standaloneCourse.courseId())
                        .with(studentJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.purchasedCourseIds", hasItem(standaloneCourse.courseId())));

        mockMvc.perform(get("/api/v1/subscriptions/me/courses")
                        .with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/api/v1/subscriptions/me/courses/" + goldCourse.courseId() + "/access")
                        .with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasAccess").value(true));
    }

    @Test
    @DisplayName("Student from another company cannot purchase company 1 course")
    void shouldRejectCrossCompanyPurchase() throws Exception {
        var company2Student = jwt().jwt(j -> j.subject("other-student").claim("company_id", 2L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        mockMvc.perform(post("/api/v1/subscriptions/courses/" + standaloneCourse.courseId())
                        .with(company2Student))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Unauthenticated requests to subscription endpoints return 401")
    void shouldRejectUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/api/v1/subscriptions/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Only ADMIN/ASSOCIATE can configure package plans and students can view plans and their orders")
    void shouldEnforcePlanRoleAndExposeOrders() throws Exception {
        var adminJwt = jwt().jwt(j -> j.subject("admin-1").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        var studentJwt = jwt().jwt(j -> j.subject("student-orders").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        UpsertPackagePlanRequest planReq = new UpsertPackagePlanRequest(
                SubscriptionPackage.GOLD, new BigDecimal("149.00"), 60, true);

        mockMvc.perform(put("/api/v1/subscriptions/plans")
                        .with(studentJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(planReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/subscriptions/plans")
                        .with(adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(planReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(149.0));

        mockMvc.perform(get("/api/v1/subscriptions/plans").with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].subscriptionPackage").value("GOLD"));

        mockMvc.perform(post("/api/v1/subscriptions/courses/" + standaloneCourse.courseId()).with(studentJwt))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/subscriptions/me/orders").with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].orderType").value("COURSE"));
    }
}
