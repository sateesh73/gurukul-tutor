package com.gurukul;

import com.gurukul.dto.CourseAccessResponse;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.SubscriptionStatus;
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
 * End-to-end functional test using real Keycloak users (real signed JWTs)
 * and real MongoDB via Testcontainers over HTTP.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@DisplayName("End-to-End Functional Tests with Real Keycloak Users & MongoDB")
class CourseSubscriptionE2EFunctionalTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MongoTemplate mongoTemplate;

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static String teacherToken;
    private static String studentToken;
    private static String studentSubUuid;

    @BeforeAll
    static void setUpKeycloakUsers(@Autowired GenericContainer<?> keycloakContainer) throws Exception {
        String kcBase = "http://" + keycloakContainer.getHost() + ":" + keycloakContainer.getMappedPort(8080);

        // 1. Get admin token in master realm
        String adminToken = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "admin-cli", null, "admin", "admin");

        // 2. Create realm roles TEACHER and STUDENT in master realm
        createRealmRole(kcBase, adminToken, "TEACHER");
        createRealmRole(kcBase, adminToken, "STUDENT");

        // 3. Create public direct-grant client for test token retrieval
        createDirectGrantClient(kcBase, adminToken, "course-e2e-client");

        // 4. Provision teacher1 (role TEACHER) and student1 (role STUDENT)
        createUserWithRole(kcBase, adminToken, "teacher1", "pass123", "TEACHER");
        studentSubUuid = createUserWithRole(kcBase, adminToken, "student1", "pass123", "STUDENT");

        // 5. Fetch real signed JWTs for both users
        teacherToken = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "course-e2e-client", null, "teacher1", "pass123");
        studentToken = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "course-e2e-client", null, "student1", "pass123");
    }

    @Test
    @DisplayName("Full E2E: real Keycloak users, role enforcement, package access, standalone purchase, and MongoDB persistence")
    void fullEndToEndCourseAndSubscriptionFlow() throws Exception {
        mongoTemplate.dropCollection("courses");
        mongoTemplate.dropCollection("subscriptions");

        String baseUrl = "http://localhost:" + port;

        // 1. Unauthenticated request is rejected with 401
        HttpResponse<String> unauthResp = sendGet(baseUrl + "/api/v1/courses", null);
        assertThat(unauthResp.statusCode()).isEqualTo(401);

        // 2. Student (access level 4) cannot create a course -> 403
        CreateCourseRequest forbiddenReq = new CreateCourseRequest("Blocked Course", "No perm", new BigDecimal("10.00"), SubscriptionPackage.SILVER);
        HttpResponse<String> forbiddenResp = sendPost(baseUrl + "/api/v1/courses", studentToken, forbiddenReq);
        assertThat(forbiddenResp.statusCode()).isEqualTo(403);

        // 3. Teacher (access level 3) creates SILVER, GOLD, PLATINUM, and NONE (standalone) courses
        CourseDto silver = createCourse(baseUrl, teacherToken, "E2E Silver", SubscriptionPackage.SILVER);
        CourseDto gold = createCourse(baseUrl, teacherToken, "E2E Gold", SubscriptionPackage.GOLD);
        CourseDto platinum = createCourse(baseUrl, teacherToken, "E2E Platinum", SubscriptionPackage.PLATINUM);
        CourseDto standalone = createCourse(baseUrl, teacherToken, "E2E Standalone", SubscriptionPackage.NONE);

        // 4. Student subscribes to GOLD package
        HttpResponse<String> subResp = sendPost(baseUrl + "/api/v1/subscriptions/packages",
                studentToken, new SubscribePackageRequest(SubscriptionPackage.GOLD, 30));
        assertThat(subResp.statusCode()).isEqualTo(201);
        SubscriptionDto subscription = MAPPER.readValue(subResp.body(), SubscriptionDto.class);

        // Verify userId stored in MongoDB is the immutable Keycloak 'sub' UUID, NOT username 'student1'
        assertThat(subscription.userId()).isEqualTo(studentSubUuid);
        assertThat(subscription.activePackage()).isEqualTo(SubscriptionPackage.GOLD);
        assertThat(subscription.status()).isEqualTo(SubscriptionStatus.ACTIVE);

        // 5. Accessible courses for GOLD: silver + gold (NOT platinum, NOT standalone)
        List<CourseDto> accessible = getAccessibleCourses(baseUrl, studentToken);
        assertThat(accessible)
                .extracting(CourseDto::courseId)
                .containsExactlyInAnyOrder(silver.courseId(), gold.courseId());

        // 6. Standalone course is initially inaccessible, then student purchases it
        assertThat(checkAccess(baseUrl, studentToken, standalone.courseId())).isFalse();

        HttpResponse<String> purchaseResp = sendPost(baseUrl + "/api/v1/subscriptions/courses/" + standalone.courseId(),
                studentToken, null);
        assertThat(purchaseResp.statusCode()).isEqualTo(201);
        assertThat(checkAccess(baseUrl, studentToken, standalone.courseId())).isTrue();
        assertThat(checkAccess(baseUrl, studentToken, platinum.courseId())).isFalse();

        // 7. Accessible courses now include silver, gold, AND standalone
        assertThat(getAccessibleCourses(baseUrl, studentToken))
                .extracting(CourseDto::courseId)
                .containsExactlyInAnyOrder(silver.courseId(), gold.courseId(), standalone.courseId());

        // 8. Cancel package -> standalone course remains accessible, package courses are revoked
        HttpResponse<String> cancelResp = sendDelete(baseUrl + "/api/v1/subscriptions/packages", studentToken);
        assertThat(cancelResp.statusCode()).isEqualTo(200);

        assertThat(getAccessibleCourses(baseUrl, studentToken))
                .extracting(CourseDto::courseId)
                .containsExactly(standalone.courseId());
    }

    private CourseDto createCourse(String baseUrl, String token, String name, SubscriptionPackage pkg) throws Exception {
        HttpResponse<String> resp = sendPost(baseUrl + "/api/v1/courses", token,
                new CreateCourseRequest(name, "E2E course", new BigDecimal("29.99"), pkg));
        assertThat(resp.statusCode()).isEqualTo(201);
        return MAPPER.readValue(resp.body(), CourseDto.class);
    }

    private List<CourseDto> getAccessibleCourses(String baseUrl, String token) throws Exception {
        HttpResponse<String> resp = sendGet(baseUrl + "/api/v1/subscriptions/me/courses", token);
        assertThat(resp.statusCode()).isEqualTo(200);
        return MAPPER.readValue(resp.body(), new TypeReference<>() {});
    }

    private boolean checkAccess(String baseUrl, String token, String courseId) throws Exception {
        HttpResponse<String> resp = sendGet(baseUrl + "/api/v1/subscriptions/me/courses/" + courseId + "/access", token);
        assertThat(resp.statusCode()).isEqualTo(200);
        return MAPPER.readValue(resp.body(), CourseAccessResponse.class).hasAccess();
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

    private static HttpResponse<String> sendDelete(String url, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder().uri(URI.create(url)).DELETE();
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

    private static void createRealmRole(String kcBase, String adminToken, String roleName) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/roles"))
                .header("Authorization", "Bearer " + adminToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(Map.of("name", roleName))))
                .build();
        HTTP.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static void createDirectGrantClient(String kcBase, String adminToken, String clientId) throws Exception {
        Map<String, Object> client = Map.of(
                "clientId", clientId,
                "enabled", true,
                "publicClient", true,
                "directAccessGrantsEnabled", true
        );
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/clients"))
                .header("Authorization", "Bearer " + adminToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(client)))
                .build();
        HTTP.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static String createUserWithRole(String kcBase, String adminToken, String username, String password, String roleName) throws Exception {
        Map<String, Object> user = Map.of(
                "username", username,
                "enabled", true,
                "email", username + "@gurukul.com",
                "firstName", username,
                "lastName", "Test",
                "emailVerified", true,
                "credentials", List.of(Map.of("type", "password", "value", password, "temporary", false))
        );
        HttpRequest createReq = HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/users"))
                .header("Authorization", "Bearer " + adminToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(user)))
                .build();
        HTTP.send(createReq, HttpResponse.BodyHandlers.ofString());

        // Fetch created user ID
        HttpResponse<String> usersResp = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(kcBase + "/admin/realms/master/users?username=" + username))
                .header("Authorization", "Bearer " + adminToken)
                .GET().build(), HttpResponse.BodyHandlers.ofString());
        List<Map<String, Object>> users = MAPPER.readValue(usersResp.body(), new TypeReference<>() {});
        String userId = (String) users.getFirst().get("id");

        // Fetch role representation and assign to user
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
