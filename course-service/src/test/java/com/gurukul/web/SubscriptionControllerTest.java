package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionPackage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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

    private final ObjectMapper objectMapper = new ObjectMapper();

    private CourseDto goldCourse;
    private CourseDto standaloneCourse;

    @BeforeEach
    void setUp() {
        courseService.findAll().forEach(c -> courseService.delete(c.courseId()));
        goldCourse = courseService.create(new CreateCourseRequest("Gold API Course", "Gold tier", new BigDecimal("49.00"), SubscriptionPackage.GOLD));
        standaloneCourse = courseService.create(new CreateCourseRequest("Standalone API Course", "Independent", new BigDecimal("29.00"), SubscriptionPackage.NONE));
    }

    @Test
    @DisplayName("Authenticated student can subscribe to package, purchase standalone course, and check access")
    void shouldManageUserSubscriptionAndAccess() throws Exception {
        var studentJwt = jwt().jwt(j -> j.subject("sateesh-student"))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        // Subscribe to GOLD package
        mockMvc.perform(post("/api/v1/subscriptions/packages")
                        .with(studentJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubscribePackageRequest(SubscriptionPackage.GOLD, 30))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.activePackage").value("GOLD"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // Standalone course is not accessible yet
        mockMvc.perform(get("/api/v1/subscriptions/me/courses/" + standaloneCourse.courseId() + "/access")
                        .with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasAccess").value(false));

        // Purchase standalone course
        mockMvc.perform(post("/api/v1/subscriptions/courses/" + standaloneCourse.courseId())
                        .with(studentJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.purchasedCourseIds", hasItem(standaloneCourse.courseId())));

        // Both goldCourse and standaloneCourse are now accessible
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
    @DisplayName("Unauthenticated requests to subscription endpoints return 401")
    void shouldRejectUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/api/v1/subscriptions/me"))
                .andExpect(status().isUnauthorized());
    }
}
