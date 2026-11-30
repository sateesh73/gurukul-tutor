package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.client.CourseClient;
import com.gurukul.client.SubscriptionClient;
import com.gurukul.dto.*;
import com.gurukul.events.QuizEventPublisher;
import com.gurukul.exception.BadRequestException;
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
import java.util.Map;
import java.util.Set;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QuizSyncAndAsyncIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CourseClient courseClient;

    @MockitoBean
    private SubscriptionClient subscriptionClient;

    @MockitoBean
    private QuizEventPublisher quizEventPublisher;

    @Test
    void shouldValidateCourseSyncOnCreateGateCourseQuizAttemptsAndPublishAsyncEventWhenPassed() throws Exception {
        UpsertQuizRequest req = new UpsertQuizRequest(
                "course-77",
                "Linked Course Quiz",
                "Verifies sync course check and async pass event",
                "CS",
                List.of("cs"),
                QuizStatus.PUBLISHED,
                15,
                60.0,
                2,
                0.0,
                false,
                false,
                true,
                List.of(new QuizQuestionDto(
                        "q1", "1 + 1 = ?", QuestionType.SINGLE_CHOICE,
                        List.of(new QuizOptionDto("o1", "2"), new QuizOptionDto("o2", "3")),
                        Set.of("o1"), 10, "1+1=2"
                ))
        );
        String body = objectMapper.writeValueAsString(req);

        // 1. Sync validation rejects missing course with 400
        doThrow(new BadRequestException("Referenced course not found: course-77"))
                .when(courseClient).validateCourseExists("course-77");

        mockMvc.perform(post("/api/v1/quizzes")
                        .with(jwt().jwt(j -> j.subject("teacher-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        // 2. Sync validation succeeds -> 201 Created
        doNothing().when(courseClient).validateCourseExists("course-77");

        MvcResult createdRes = mockMvc.perform(post("/api/v1/quizzes")
                        .with(jwt().jwt(j -> j.subject("teacher-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        QuizDto created = objectMapper.readValue(createdRes.getResponse().getContentAsString(), QuizDto.class);

        when(courseClient.getCourseSummary("course-77"))
                .thenReturn(new CourseClient.CourseSummary("course-77", 2L, "PUBLISHED", BigDecimal.TEN, "GOLD"));

        // 2b. Student without subscription is denied starting course-linked quiz -> 403
        doThrow(new AccessDeniedException("Active course subscription required"))
                .when(subscriptionClient).requireStudentCourseAccess("course-77", "GOLD");

        mockMvc.perform(post("/api/v1/quizzes/" + created.quizId() + "/attempts/start")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());

        // 3. Student with entitlement starts and passes attempt -> async QuizAttemptPassed event published
        doNothing().when(subscriptionClient).requireStudentCourseAccess("course-77", "GOLD");

        MvcResult startRes = mockMvc.perform(post("/api/v1/quizzes/" + created.quizId() + "/attempts/start")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk())
                .andReturn();

        QuizAttemptStartDto started = objectMapper.readValue(startRes.getResponse().getContentAsString(), QuizAttemptStartDto.class);

        mockMvc.perform(post("/api/v1/quizzes/" + created.quizId() + "/attempts/" + started.attemptId() + "/submit")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SaveAnswersRequest(Map.of("q1", Set.of("o1"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultsVisible").value(true))
                .andExpect(jsonPath("$.passed").value(true))
                .andExpect(jsonPath("$.percentage").value(100.0));

        verify(quizEventPublisher).publishQuizAttemptPassed(2L, "stu-1", "course-77", created.quizId(), 100.0);
    }
}
