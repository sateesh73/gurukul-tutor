package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.LessonType;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.UpsertLessonRequest;
import org.junit.jupiter.api.AfterAll;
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

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, CourseRestAssuredIntegrationTest.TestJwtConfig.class})
class CourseRestAssuredIntegrationTest {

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

    @AfterAll
    static void cleanTempUploads() throws IOException {
        Path tempUploads = Path.of(System.getProperty("java.io.tmpdir"), "gurukul-course-media-test");
        if (Files.exists(tempUploads)) {
            try (var walk = Files.walk(tempUploads)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                });
            }
        }
    }

    @Test
    void courseLessonMediaProgressAndSandboxEndpointsWorkEndToEnd() {
        // 1. Unauthenticated -> 401
        client.get("/api/v1/courses", null)
                .then()
                .statusCode(401);

        // 2. Create course -> 201
        CreateCourseRequest createReq = new CreateCourseRequest(
                "REST Assured Java",
                "Complete API course",
                new BigDecimal("29.99"),
                SubscriptionPackage.SILVER,
                CourseStatus.PUBLISHED,
                "Programming",
                "All",
                List.of("Java"),
                null,
                null,
                List.of(new CourseModuleDto("m1", "Module 1", 1, List.of(
                        new LessonDto("l1", "Intro", LessonType.TEXT, 5, true)
                )))
        );

        String courseId = client.post("/api/v1/courses", createReq, teacherToken)
                .then()
                .statusCode(201)
                .body("courseId", notNullValue())
                .body("name", equalTo("REST Assured Java"))
                .extract()
                .path("courseId");

        // 3. List, Page, Get, Update, Status Patch
        client.get("/api/v1/courses", teacherToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/courses/page?page=0&size=10", teacherToken)
                .then()
                .statusCode(200)
                .body("content.size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/courses/" + courseId, studentToken)
                .then()
                .statusCode(200)
                .body("courseId", equalTo(courseId));

        client.put("/api/v1/courses/" + courseId, createReq, teacherToken)
                .then()
                .statusCode(200);

        client.patch("/api/v1/courses/" + courseId + "/status?status=PUBLISHED", null, teacherToken)
                .then()
                .statusCode(200)
                .body("status", equalTo("PUBLISHED"));

        // 4. Lesson CRUD + Multipart Video Upload + Media Stream
        UpsertLessonRequest textLesson = new UpsertLessonRequest(
                "l2", "Lesson Two", LessonType.TEXT, 10, true, "# Lesson Two", null);
        client.post("/api/v1/courses/" + courseId + "/modules/m1/lessons", textLesson, teacherToken)
                .then()
                .statusCode(201)
                .body("lessonId", equalTo("l2"));

        client.get("/api/v1/courses/" + courseId + "/modules/m1/lessons", teacherToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(2));

        client.get("/api/v1/courses/" + courseId + "/modules/m1/lessons/l2", teacherToken)
                .then()
                .statusCode(200)
                .body("title", equalTo("Lesson Two"));

        client.get("/api/v1/courses/" + courseId + "/lessons/l2/content", studentToken)
                .then()
                .statusCode(200)
                .body("textContent", equalTo("# Lesson Two"));

        UpsertLessonRequest updatedLesson = new UpsertLessonRequest(
                "l2", "Lesson Two Updated", LessonType.TEXT, 12, true, "# Updated", null);
        client.put("/api/v1/courses/" + courseId + "/modules/m1/lessons/l2", updatedLesson, teacherToken)
                .then()
                .statusCode(200)
                .body("title", equalTo("Lesson Two Updated"));

        String uploadedLessonId = client.postMultipart(
                        "/api/v1/courses/" + courseId + "/modules/m1/lessons/upload",
                        teacherToken,
                        "file",
                        "sample.mp4",
                        "fake-video-bytes".getBytes(StandardCharsets.UTF_8),
                        "video/mp4",
                        Map.of("title", "Uploaded Video", "durationMinutes", "4", "preview", "true"))
                .then()
                .statusCode(201)
                .body("lessonId", notNullValue())
                .extract()
                .path("lessonId");

        client.postMultipart(
                        "/api/v1/courses/" + courseId + "/modules/m1/lessons/" + uploadedLessonId + "/video",
                        teacherToken,
                        "file",
                        "sample2.mp4",
                        "fake-video-bytes-2".getBytes(StandardCharsets.UTF_8),
                        "video/mp4",
                        Map.of())
                .then()
                .statusCode(200);

        String accessUrl = client.get("/api/v1/courses/" + courseId + "/lessons/" + uploadedLessonId + "/content", studentToken)
                .then()
                .statusCode(200)
                .body("accessUrl", notNullValue())
                .extract()
                .path("accessUrl");

        if (accessUrl.startsWith("http")) {
            io.restassured.RestAssured.get(accessUrl).then().statusCode(200);
        } else {
            client.get(accessUrl, studentToken).then().statusCode(200);
        }

        // 5. Progress endpoints
        client.post("/api/v1/progress/courses/" + courseId + "/lessons/l1/complete", null, studentToken)
                .then()
                .statusCode(200)
                .body("courseId", equalTo(courseId));

        client.get("/api/v1/progress/courses/" + courseId, studentToken)
                .then()
                .statusCode(200)
                .body("courseId", equalTo(courseId));

        client.get("/api/v1/progress/me", studentToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        // 6. Sandbox endpoints
        client.get("/api/v1/courses/sandbox/languages", studentToken)
                .then()
                .statusCode(200);

        client.post("/api/v1/courses/sandbox/run",
                        Map.of("languageId", 62, "sourceCode", "public class Main { public static void main(String[] a) {} }"),
                        studentToken)
                .then()
                .statusCode(200);

        // 7. Delete lesson & delete course
        client.delete("/api/v1/courses/" + courseId + "/modules/m1/lessons/l2", teacherToken)
                .then()
                .statusCode(204);

        client.delete("/api/v1/courses/" + courseId, teacherToken)
                .then()
                .statusCode(204);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestJwtConfig {

        @Bean
        @Primary
        JwtDecoder restAssuredCourseJwtDecoder() {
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
