package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.dto.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QuizControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private UpsertQuizRequest sampleQuizRequest(QuizStatus status) {
        return new UpsertQuizRequest(
                "course-101",
                "Spring Security Mastery",
                "MCQ assessment for OAuth2 and RBAC",
                "Backend",
                List.of("spring", "security"),
                status,
                20,
                60.0,
                3,
                0.0,
                false,
                false,
                true,
                List.of(
                        new QuizQuestionDto("q1", "Which HTTP status indicates missing authentication?",
                                QuestionType.SINGLE_CHOICE,
                                List.of(new QuizOptionDto("o1", "401"), new QuizOptionDto("o2", "403")),
                                Set.of("o1"), 5, "401 Unauthorized means authentication is required."),
                        new QuizQuestionDto("q2", "Which HTTP status indicates insufficient permissions?",
                                QuestionType.SINGLE_CHOICE,
                                List.of(new QuizOptionDto("o3", "401"), new QuizOptionDto("o4", "403")),
                                Set.of("o4"), 5, "403 Forbidden means permissions are insufficient.")
                )
        );
    }

    @Test
    void shouldAllowPublicActuatorHealthAndRejectUnauthenticated() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/v1/quizzes/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    @Test
    void shouldRestrictCreateUpdateDeleteStrictlyToTeacher() throws Exception {
        String body = objectMapper.writeValueAsString(sampleQuizRequest(QuizStatus.PUBLISHED));

        // Student cannot create quiz -> 403
        mockMvc.perform(post("/api/v1/quizzes")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        // Admin, Gurukul Admin, and Associate without TEACHER role cannot create quiz -> 403
        for (String role : new String[]{"ROLE_ADMIN", "ROLE_GURUKUL_ADMIN", "ROLE_ASSOCIATE"}) {
            mockMvc.perform(post("/api/v1/quizzes")
                            .with(jwt().jwt(j -> j.subject("staff-" + role).claim("company_id", 2L))
                                    .authorities(new SimpleGrantedAuthority(role)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void shouldExecuteFullExamScoringReviewAndAnalyticsFlow() throws Exception {
        String teacherBody = objectMapper.writeValueAsString(sampleQuizRequest(QuizStatus.PUBLISHED));

        // 1. Teacher creates quiz
        MvcResult createRes = mockMvc.perform(post("/api/v1/quizzes")
                        .with(jwt().jwt(j -> j.subject("teacher-1").claim("preferred_username", "ananya").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(teacherBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalMarks").value(10))
                .andReturn();

        QuizDto created = objectMapper.readValue(createRes.getResponse().getContentAsString(), QuizDto.class);
        String quizId = created.quizId();

        // 2. Student views quiz -> answer key must be hidden
        mockMvc.perform(get("/api/v1/quizzes/" + quizId)
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("preferred_username", "aarav").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].correctOptionIds").isEmpty())
                .andExpect(jsonPath("$.questions[0].explanation").doesNotExist());

        // 3. Student starts attempt
        MvcResult startRes = mockMvc.perform(post("/api/v1/quizzes/" + quizId + "/attempts/start")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("preferred_username", "aarav").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andReturn();

        QuizAttemptStartDto started = objectMapper.readValue(startRes.getResponse().getContentAsString(), QuizAttemptStartDto.class);

        // 4. Student auto-saves partial answer
        mockMvc.perform(put("/api/v1/quizzes/" + quizId + "/attempts/" + started.attemptId() + "/answers")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SaveAnswersRequest(Map.of("q1", Set.of("o1"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.savedAnswers.q1[0]").value("o1"));

        // 5. Student submits final answer -> 100% pass!
        mockMvc.perform(post("/api/v1/quizzes/" + quizId + "/attempts/" + started.attemptId() + "/submit")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SaveAnswersRequest(Map.of("q2", Set.of("o4"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.earnedMarks").value(10.0))
                .andExpect(jsonPath("$.percentage").value(100.0))
                .andExpect(jsonPath("$.passed").value(true))
                .andExpect(jsonPath("$.questionResults[0].correct").value(true));

        // 6. Student submits review & feedback
        MvcResult reviewRes = mockMvc.perform(post("/api/v1/quizzes/" + quizId + "/reviews")
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("preferred_username", "aarav").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateReviewRequest(5, DifficultyRating.MEDIUM, "Very clear MCQs!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rating").value(5))
                .andReturn();

        QuizReviewDto review = objectMapper.readValue(reviewRes.getResponse().getContentAsString(), QuizReviewDto.class);

        // 7. Owning Teacher responds to feedback & checks analytics
        mockMvc.perform(patch("/api/v1/quizzes/" + quizId + "/reviews/" + review.reviewId() + "/response")
                        .with(jwt().jwt(j -> j.subject("teacher-1").claim("preferred_username", "ananya").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TeacherReviewResponseRequest("Glad it helped!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teacherResponse").value("Glad it helped!"));

        mockMvc.perform(get("/api/v1/quizzes/" + quizId + "/analytics")
                        .with(jwt().jwt(j -> j.subject("teacher-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAttempts").value(1))
                .andExpect(jsonPath("$.passRatePercentage").value(100.0))
                .andExpect(jsonPath("$.averagePercentage").value(100.0));

        // 8. Student, GURUKUL_ADMIN, and ASSOCIATE cannot mutate quiz, reply to reviews, or view teacher analytics -> 403
        mockMvc.perform(delete("/api/v1/quizzes/" + quizId)
                        .with(jwt().jwt(j -> j.subject("stu-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());

        for (String role : new String[]{"ROLE_GURUKUL_ADMIN", "ROLE_ASSOCIATE", "ROLE_ADMIN"}) {
            var nonTeacher = jwt().jwt(j -> j.subject("non-teacher").claim("company_id", 2L))
                    .authorities(new SimpleGrantedAuthority(role));
            mockMvc.perform(put("/api/v1/quizzes/" + quizId)
                            .with(nonTeacher)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(teacherBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/api/v1/quizzes/" + quizId + "/status")
                            .param("status", "ARCHIVED")
                            .with(nonTeacher))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/v1/quizzes/" + quizId).with(nonTeacher))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/quizzes/" + quizId + "/analytics").with(nonTeacher))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/api/v1/quizzes/" + quizId + "/reviews/" + review.reviewId() + "/response")
                            .with(nonTeacher)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new TeacherReviewResponseRequest("Blocked"))))
                    .andExpect(status().isForbidden());
        }

        // 9. Owning teacher deletes quiz -> 204
        mockMvc.perform(delete("/api/v1/quizzes/" + quizId)
                        .with(jwt().jwt(j -> j.subject("teacher-1").claim("company_id", 2L))
                                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"))))
                .andExpect(status().isNoContent());

        assertThat(quizId).isNotBlank();
    }
}
