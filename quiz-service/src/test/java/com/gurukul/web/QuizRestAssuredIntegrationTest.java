package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.dto.CreateReviewRequest;
import com.gurukul.dto.DifficultyRating;
import com.gurukul.dto.QuestionType;
import com.gurukul.dto.QuizOptionDto;
import com.gurukul.dto.QuizQuestionDto;
import com.gurukul.dto.QuizStatus;
import com.gurukul.dto.SaveAnswersRequest;
import com.gurukul.dto.TeacherReviewResponseRequest;
import com.gurukul.dto.UpsertQuizRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, QuizRestAssuredIntegrationTest.TestJwtConfig.class})
class QuizRestAssuredIntegrationTest {

    @LocalServerPort
    private int port;

    private RestAssuredApiClient client;
    private String teacherToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        client = new RestAssuredApiClient(port);
        teacherToken = RestAssuredApiClient.tokenFor("teacher1", 1L, "TEACHER");
        studentToken = RestAssuredApiClient.tokenFor("student1", 1L, "STUDENT");
    }

    @Test
    void quizAttemptAndReviewEndpointsWorkEndToEnd() {
        client.get("/api/v1/quizzes", null)
                .then()
                .statusCode(401);

        client.get("/api/v1/quizzes/me", teacherToken)
                .then()
                .statusCode(200)
                .body("staff", equalTo(true));

        UpsertQuizRequest createReq = new UpsertQuizRequest(
                "course-1",
                "Java Basics Quiz",
                "Core Java MCQ",
                "Java",
                List.of("java"),
                QuizStatus.DRAFT,
                15,
                50.0,
                3,
                0.0,
                false,
                false,
                true,
                List.of(new QuizQuestionDto(
                        "q1",
                        "What is JVM?",
                        QuestionType.SINGLE_CHOICE,
                        List.of(
                                new QuizOptionDto("o1", "Java Virtual Machine"),
                                new QuizOptionDto("o2", "Java Variable Method")
                        ),
                        Set.of("o1"),
                        10,
                        "JVM executes Java bytecode"
                ))
        );

        String quizId = client.post("/api/v1/quizzes", createReq, teacherToken)
                .then()
                .statusCode(201)
                .body("quizId", notNullValue())
                .extract()
                .path("quizId");

        client.get("/api/v1/quizzes", teacherToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/quizzes/page?page=0&size=10", teacherToken)
                .then()
                .statusCode(200)
                .body("content.size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/quizzes/" + quizId, teacherToken)
                .then()
                .statusCode(200)
                .body("title", equalTo("Java Basics Quiz"));

        client.put("/api/v1/quizzes/" + quizId, createReq, teacherToken)
                .then()
                .statusCode(200);

        client.patch("/api/v1/quizzes/" + quizId + "/status?status=PUBLISHED", null, teacherToken)
                .then()
                .statusCode(200)
                .body("status", equalTo("PUBLISHED"));

        // Attempts flow
        String attemptId = client.post("/api/v1/quizzes/" + quizId + "/attempts/start", null, studentToken)
                .then()
                .statusCode(200)
                .body("attemptId", notNullValue())
                .extract()
                .path("attemptId");

        client.put("/api/v1/quizzes/" + quizId + "/attempts/" + attemptId + "/answers",
                        new SaveAnswersRequest(Map.of("q1", Set.of("o1"))),
                        studentToken)
                .then()
                .statusCode(200);

        client.post("/api/v1/quizzes/" + quizId + "/attempts/" + attemptId + "/submit",
                        new SaveAnswersRequest(Map.of("q1", Set.of("o1"))),
                        studentToken)
                .then()
                .statusCode(200)
                .body("passed", equalTo(true));

        client.get("/api/v1/quizzes/" + quizId + "/attempts/me", studentToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/quizzes/attempts/me", studentToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/quizzes/" + quizId + "/analytics", teacherToken)
                .then()
                .statusCode(200);

        // Reviews flow
        String reviewId = client.post("/api/v1/quizzes/" + quizId + "/reviews",
                        new CreateReviewRequest(5, DifficultyRating.MEDIUM, "Great quiz!"),
                        studentToken)
                .then()
                .statusCode(201)
                .body("reviewId", notNullValue())
                .extract()
                .path("reviewId");

        client.get("/api/v1/quizzes/" + quizId + "/reviews", studentToken)
                .then()
                .statusCode(200)
                .body("totalReviews", greaterThanOrEqualTo(1));

        client.patch("/api/v1/quizzes/" + quizId + "/reviews/" + reviewId + "/response",
                        new TeacherReviewResponseRequest("Thanks for the feedback!"),
                        teacherToken)
                .then()
                .statusCode(200)
                .body("teacherResponse", equalTo("Thanks for the feedback!"));

        client.delete("/api/v1/quizzes/" + quizId + "/reviews/" + reviewId, studentToken)
                .then()
                .statusCode(204);

        client.delete("/api/v1/quizzes/" + quizId, teacherToken)
                .then()
                .statusCode(204);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestJwtConfig {

        @Bean
        @Primary
        JwtDecoder restAssuredQuizJwtDecoder() {
            return token -> {
                String username = "teacher1";
                long companyId = 1L;
                List<String> roles = List.of("TEACHER");
                if (token != null && token.startsWith("test-jwt.")) {
                    String decoded = new String(
                            Base64.getUrlDecoder().decode(token.substring("test-jwt.".length())),
                            StandardCharsets.UTF_8
                    );
                    String[] parts = decoded.split("\\|", 3);
                    if (parts.length == 3) {
                        username = parts[0];
                        companyId = Long.parseLong(parts[1]);
                        roles = Arrays.asList(parts[2].split(","));
                    }
                }
                Map<String, Object> claims = new HashMap<>();
                claims.put("sub", username);
                claims.put("preferred_username", username);
                claims.put("company_id", companyId);
                claims.put("roles", roles);
                claims.put("realm_access", Map.of("roles", roles));
                return new Jwt(
                        token,
                        Instant.now(),
                        Instant.now().plusSeconds(3600),
                        Map.of("alg", "none"),
                        claims
                );
            };
        }
    }
}
