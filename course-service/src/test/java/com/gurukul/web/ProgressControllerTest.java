package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.LessonType;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.subscription.SubscriptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@DisplayName("Progress Controller Integration Tests")
class ProgressControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CourseService courseService;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private MongoTemplate mongoTemplate;

    private CourseDto course;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("courses");
        mongoTemplate.dropCollection("subscriptions");
        mongoTemplate.dropCollection("enrollment_progress");

        course = courseService.create(1L, new CreateCourseRequest(
                "Progress API Course",
                "Desc",
                new BigDecimal("25.00"),
                SubscriptionPackage.SILVER,
                CourseStatus.PUBLISHED,
                "CS",
                "All",
                null,
                List.of(new CourseModuleDto("m1", "Mod 1", 1, List.of(
                        new LessonDto("l1", "Lesson 1", LessonType.VIDEO, 10, false)
                )))
        ));
    }

    @Test
    @DisplayName("Subscribed student can complete lesson via API and earn certificate")
    void shouldCompleteLessonAndEarnCertificate() throws Exception {
        var studentJwt = jwt().jwt(j -> j.subject("student-api-1").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        mockMvc.perform(post("/api/v1/progress/courses/" + course.courseId() + "/lessons/l1/complete")
                        .with(studentJwt))
                .andExpect(status().isForbidden());

        subscriptionService.subscribeToPackage("student-api-1", 1L, new SubscribePackageRequest(SubscriptionPackage.SILVER, 30));

        mockMvc.perform(post("/api/v1/progress/courses/" + course.courseId() + "/lessons/l1/complete")
                        .with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.progressPercent").value(100.0))
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.certificateId").isNotEmpty());

        mockMvc.perform(get("/api/v1/progress/me").with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].courseId").value(course.courseId()));
    }
}
