package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.client.SubscriptionClient;
import com.gurukul.dto.*;
import com.gurukul.events.CourseEventPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CourseSyncAndAsyncIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private SubscriptionClient subscriptionClient;

    @MockitoBean
    private CourseEventPublisher courseEventPublisher;

    @Test
    void shouldEnforceSyncSubscriptionCheckOnCreateAndLessonAccessAndPublishAsyncDelete() throws Exception {
        CreateCourseRequest req = new CreateCourseRequest(
                "Integration Physics",
                "Sync/Async test course",
                BigDecimal.valueOf(49.00),
                SubscriptionPackage.GOLD,
                CourseStatus.PUBLISHED,
                "Science",
                "UG",
                List.of("physics"),
                List.of(new CourseModuleDto("m1", "Module 1", 1, List.of(
                        new LessonDto("l-preview", "Free Preview", LessonType.TEXT, 5, true, "Free text", null, null, null),
                        new LessonDto("l-paid", "Paid Lesson", LessonType.TEXT, 15, false, "Paid text", null, null, null)
                )))
        );
        String body = objectMapper.writeValueAsString(req);

        // 1. Sync denial when company lacks active COURSE subscription
        doThrow(new AccessDeniedException("Company does not have an active COURSE product subscription."))
                .when(subscriptionClient).requireCompanyCourseProductActive();

        mockMvc.perform(post("/api/v1/courses")
                        .with(jwt().jwt(j -> j.subject("teacher-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        // 2. Sync success when company has active COURSE subscription
        doNothing().when(subscriptionClient).requireCompanyCourseProductActive();

        MvcResult createdRes = mockMvc.perform(post("/api/v1/courses")
                        .with(jwt().jwt(j -> j.subject("teacher-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        CourseDto created = objectMapper.readValue(createdRes.getResponse().getContentAsString(), CourseDto.class);
        String courseId = created.courseId();

        // 3. Preview lesson skips student entitlement check
        mockMvc.perform(get("/api/v1/courses/" + courseId + "/lessons/l-preview/content")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk());
        verify(subscriptionClient, never()).requireStudentCourseAccess(eq(courseId), eq(SubscriptionPackage.GOLD));

        // 4. Paid lesson enforces student entitlement check -> 403 when denied, 200 when allowed
        doThrow(new AccessDeniedException("Active subscription required"))
                .when(subscriptionClient).requireStudentCourseAccess(courseId, SubscriptionPackage.GOLD);

        mockMvc.perform(get("/api/v1/courses/" + courseId + "/lessons/l-paid/content")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());

        doNothing().when(subscriptionClient).requireStudentCourseAccess(courseId, SubscriptionPackage.GOLD);
        mockMvc.perform(get("/api/v1/courses/" + courseId + "/lessons/l-paid/content")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk());

        // 4b. Progress completion on paid lesson enforces student entitlement check -> 403 when denied, 200 when allowed
        doThrow(new AccessDeniedException("Active subscription required"))
                .when(subscriptionClient).requireStudentCourseAccess(courseId, SubscriptionPackage.GOLD);
        mockMvc.perform(post("/api/v1/progress/courses/" + courseId + "/lessons/l-paid/complete")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());

        doNothing().when(subscriptionClient).requireStudentCourseAccess(courseId, SubscriptionPackage.GOLD);
        mockMvc.perform(post("/api/v1/progress/courses/" + courseId + "/lessons/l-paid/complete")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk());

        // 5. Deleting course publishes async CourseDeleted event
        mockMvc.perform(delete("/api/v1/courses/" + courseId)
                        .with(jwt().jwt(j -> j.subject("teacher-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"))))
                .andExpect(status().isNoContent());

        verify(courseEventPublisher).publishCourseDeleted(2L, courseId);
    }
}
