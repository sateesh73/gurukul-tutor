package com.gurukul;

import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.EnrollmentProgressDto;
import com.gurukul.dto.LessonContentDto;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.LessonType;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.UpsertLessonRequest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.containers.GenericContainer;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end functional test for course-service using real Keycloak users with company_id claims
 * and real MongoDB via Testcontainers over HTTP.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@DisplayName("End-to-End Course Functional Tests with Real Keycloak Users & MongoDB")
class CourseE2EFunctionalTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MongoTemplate mongoTemplate;

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static String teacher1Token;
    private static String student1Token;
    private static String student1SubUuid;

    private static String teacher2Token;
    private static String student2Token;

    @BeforeAll
    static void setUpKeycloakUsers(@Autowired GenericContainer<?> keycloakContainer) throws Exception {
        String kcBase = "http://" + keycloakContainer.getHost() + ":" + keycloakContainer.getMappedPort(8080);

        String adminToken = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "admin-cli", null, "admin", "admin");

        enableUnmanagedUserAttributes(kcBase, adminToken);
        createRealmRole(kcBase, adminToken, "TEACHER");
        createRealmRole(kcBase, adminToken, "STUDENT");

        createDirectGrantClientWithCompanyMapper(kcBase, adminToken, "course-e2e-client");

        createUserWithRoleAndCompany(kcBase, adminToken, "teacher1", "pass123", "TEACHER", "1");
        student1SubUuid = createUserWithRoleAndCompany(kcBase, adminToken, "student1", "pass123", "STUDENT", "1");
        createUserWithRoleAndCompany(kcBase, adminToken, "teacher2", "pass123", "TEACHER", "2");
        createUserWithRoleAndCompany(kcBase, adminToken, "student2", "pass123", "STUDENT", "2");

        teacher1Token = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "course-e2e-client", null, "teacher1", "pass123");
        student1Token = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "course-e2e-client", null, "student1", "pass123");
        teacher2Token = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "course-e2e-client", null, "teacher2", "pass123");
        student2Token = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "course-e2e-client", null, "student2", "pass123");
    }

    @Test
    @DisplayName("Full E2E: company isolation, real Keycloak users, role enforcement, curriculum, and progress")
    void fullEndToEndCourseFlow() throws Exception {
        mongoTemplate.dropCollection("courses");
        mongoTemplate.dropCollection("enrollment_progress");

        String baseUrl = "http://localhost:" + port;

        // 1. Unauthenticated request -> 401
        assertThat(sendGet(baseUrl + "/api/v1/courses", null).statusCode()).isEqualTo(401);

        // 2. Student cannot create a course -> 403
        CreateCourseRequest forbiddenReq = new CreateCourseRequest("Blocked Course", "No perm", new BigDecimal("10.00"), SubscriptionPackage.SILVER);
        assertThat(sendPost(baseUrl + "/api/v1/courses", student1Token, forbiddenReq).statusCode()).isEqualTo(403);

        // 3. Company 1 Teacher creates a published course with lessons
        CreateCourseRequest courseReq = new CreateCourseRequest(
                "C1 Java Mastery",
                "Full Java course",
                new BigDecimal("49.99"),
                SubscriptionPackage.GOLD,
                CourseStatus.PUBLISHED,
                "Programming",
                "All",
                List.of("Java"),
                null,
                null,
                List.of(new CourseModuleDto("m1", "Module 1", 1, List.of(
                        new LessonDto("l1", "Intro", LessonType.VIDEO, 10, true)
                )))
        );
        HttpResponse<String> createResp = sendPost(baseUrl + "/api/v1/courses", teacher1Token, courseReq);
        assertThat(createResp.statusCode()).isEqualTo(201);
        CourseDto c1Course = MAPPER.readValue(createResp.body(), CourseDto.class);
        assertThat(c1Course.companyId()).isEqualTo(1L);

        // 4. Company 2 Teacher creates Company 2's course
        HttpResponse<String> c2Resp = sendPost(baseUrl + "/api/v1/courses", teacher2Token,
                new CreateCourseRequest("C2 Python", "Python", new BigDecimal("39.00"), SubscriptionPackage.SILVER));
        assertThat(c2Resp.statusCode()).isEqualTo(201);

        // 5. Company 2 Student CANNOT view Company 1's course -> 403
        assertThat(sendGet(baseUrl + "/api/v1/courses/" + c1Course.courseId(), student2Token).statusCode()).isEqualTo(403);

        // 6. Company 1 Teacher adds a TEXT lesson to Module 1 via Lesson CRUD API
        UpsertLessonRequest textLessonReq = new UpsertLessonRequest(
                "l2-text", "Java Notes", LessonType.TEXT, 8, true, "# Notes\nKey concepts.", null);
        HttpResponse<String> addLessonResp = sendPost(
                baseUrl + "/api/v1/courses/" + c1Course.courseId() + "/modules/m1/lessons",
                teacher1Token, textLessonReq);
        assertThat(addLessonResp.statusCode()).isEqualTo(201);

        // 7. Company 1 Student views course, reads TEXT lesson content, and completes lessons for certificate
        assertThat(sendGet(baseUrl + "/api/v1/courses/" + c1Course.courseId(), student1Token).statusCode()).isEqualTo(200);

        HttpResponse<String> contentResp = sendGet(
                baseUrl + "/api/v1/courses/" + c1Course.courseId() + "/lessons/l2-text/content",
                student1Token);
        assertThat(contentResp.statusCode()).isEqualTo(200);
        LessonContentDto content = MAPPER.readValue(contentResp.body(), LessonContentDto.class);
        assertThat(content.textContent()).isEqualTo("# Notes\nKey concepts.");

        sendPost(baseUrl + "/api/v1/progress/courses/" + c1Course.courseId() + "/lessons/l1/complete", student1Token, null);
        HttpResponse<String> progResp = sendPost(
                baseUrl + "/api/v1/progress/courses/" + c1Course.courseId() + "/lessons/l2-text/complete",
                student1Token, null);
        assertThat(progResp.statusCode()).isEqualTo(200);
        EnrollmentProgressDto progress = MAPPER.readValue(progResp.body(), EnrollmentProgressDto.class);
        assertThat(progress.userId()).isEqualTo(student1SubUuid);
        assertThat(progress.completed()).isTrue();
        assertThat(progress.certificateId()).startsWith("CERT-");
    }

    private static HttpResponse<String> sendGet(String url, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder().uri(URI.create(url)).GET();
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> sendPost(String url, String token, Object body) throws Exception {
        String json = body != null ? MAPPER.writeValueAsString(body) : "";
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String fetchToken(String tokenUrl, String clientId, String clientSecret, String username, String password) throws Exception {
        StringBuilder form = new StringBuilder();
        form.append("grant_type=password");
        form.append("&client_id=").append(URLEncoder.encode(clientId, StandardCharsets.UTF_8));
        if (clientSecret != null) {
            form.append("&client_secret=").append(URLEncoder.encode(clientSecret, StandardCharsets.UTF_8));
        }
        form.append("&username=").append(URLEncoder.encode(username, StandardCharsets.UTF_8));
        form.append("&password=").append(URLEncoder.encode(password, StandardCharsets.UTF_8));

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(tokenUrl))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form.toString()))
                .build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(resp.statusCode()).isEqualTo(200);
        Map<String, Object> map = MAPPER.readValue(resp.body(), new TypeReference<>() {});
        return (String) map.get("access_token");
    }

    private static void enableUnmanagedUserAttributes(String kcBase, String adminToken) throws Exception {
        HttpResponse<String> profileResp = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/users/profile"))
                .header("Authorization", "Bearer " + adminToken)
                .GET().build(), HttpResponse.BodyHandlers.ofString());
        Map<String, Object> profile = MAPPER.readValue(profileResp.body(), new TypeReference<>() {});
        profile.put("unmanagedAttributePolicy", "ENABLED");
        HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/users/profile"))
                .header("Authorization", "Bearer " + adminToken)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(profile)))
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void createRealmRole(String kcBase, String adminToken, String roleName) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/roles"))
                .header("Authorization", "Bearer " + adminToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(Map.of("name", roleName))))
                .build();
        HTTP.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static void createDirectGrantClientWithCompanyMapper(String kcBase, String adminToken, String clientId) throws Exception {
        Map<String, Object> companyMapper = Map.of(
                "name", "company_id",
                "protocol", "openid-connect",
                "protocolMapper", "oidc-usermodel-attribute-mapper",
                "consentRequired", false,
                "config", Map.of(
                        "user.attribute", "company_id",
                        "claim.name", "company_id",
                        "jsonType.label", "long",
                        "id.token.claim", "true",
                        "access.token.claim", "true",
                        "userinfo.token.claim", "true"
                )
        );
        Map<String, Object> client = Map.of(
                "clientId", clientId,
                "enabled", true,
                "publicClient", true,
                "directAccessGrantsEnabled", true,
                "protocolMappers", List.of(companyMapper)
        );
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/clients"))
                .header("Authorization", "Bearer " + adminToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(client)))
                .build();
        HTTP.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static String createUserWithRoleAndCompany(String kcBase, String adminToken, String username,
                                                       String password, String roleName, String companyId) throws Exception {
        Map<String, Object> user = Map.of(
                "username", username,
                "enabled", true,
                "email", username + "@gurukul.com",
                "firstName", username,
                "lastName", "Test",
                "emailVerified", true,
                "attributes", Map.of("company_id", List.of(companyId)),
                "credentials", List.of(Map.of("type", "password", "value", password, "temporary", false))
        );
        HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/users"))
                .header("Authorization", "Bearer " + adminToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(user)))
                .build(), HttpResponse.BodyHandlers.ofString());

        HttpResponse<String> usersResp = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/users?username=" + username))
                .header("Authorization", "Bearer " + adminToken)
                .GET().build(), HttpResponse.BodyHandlers.ofString());
        List<Map<String, Object>> users = MAPPER.readValue(usersResp.body(), new TypeReference<>() {});
        String userId = (String) users.getFirst().get("id");

        HttpResponse<String> roleResp = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/roles/" + roleName))
                .header("Authorization", "Bearer " + adminToken)
                .GET().build(), HttpResponse.BodyHandlers.ofString());
        Map<String, Object> roleObj = MAPPER.readValue(roleResp.body(), new TypeReference<>() {});

        HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/users/" + userId + "/role-mappings/realm"))
                .header("Authorization", "Bearer " + adminToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(List.of(roleObj))))
                .build(), HttpResponse.BodyHandlers.ofString());

        return userId;
    }
}
