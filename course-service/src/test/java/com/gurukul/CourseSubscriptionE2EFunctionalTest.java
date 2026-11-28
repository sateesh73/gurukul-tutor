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
 * End-to-end functional test using real Keycloak users with company_id claims (real signed JWTs)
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

        // Company 1 users
        createUserWithRoleAndCompany(kcBase, adminToken, "teacher1", "pass123", "TEACHER", "1");
        student1SubUuid = createUserWithRoleAndCompany(kcBase, adminToken, "student1", "pass123", "STUDENT", "1");

        // Company 2 users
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
    @DisplayName("Full E2E: company isolation, real Keycloak users, role enforcement, package access, standalone purchase")
    void fullEndToEndCourseAndSubscriptionFlow() throws Exception {
        mongoTemplate.dropCollection("courses");
        mongoTemplate.dropCollection("subscriptions");

        String baseUrl = "http://localhost:" + port;

        // 1. Unauthenticated request -> 401
        assertThat(sendGet(baseUrl + "/api/v1/courses", null).statusCode()).isEqualTo(401);

        // 2. Student (access level 4) cannot create a course -> 403
        CreateCourseRequest forbiddenReq = new CreateCourseRequest("Blocked Course", "No perm", new BigDecimal("10.00"), SubscriptionPackage.SILVER);
        assertThat(sendPost(baseUrl + "/api/v1/courses", student1Token, forbiddenReq).statusCode()).isEqualTo(403);

        // 3. Company 1 Teacher creates SILVER, GOLD, PLATINUM, and NONE (standalone) courses
        CourseDto c1Silver = createCourse(baseUrl, teacher1Token, "C1 Silver", SubscriptionPackage.SILVER);
        CourseDto c1Gold = createCourse(baseUrl, teacher1Token, "C1 Gold", SubscriptionPackage.GOLD);
        CourseDto c1Platinum = createCourse(baseUrl, teacher1Token, "C1 Platinum", SubscriptionPackage.PLATINUM);
        CourseDto c1Standalone = createCourse(baseUrl, teacher1Token, "C1 Standalone", SubscriptionPackage.NONE);
        assertThat(c1Silver.companyId()).isEqualTo(1L);

        // 4. Company 2 Teacher creates Company 2's own GOLD course
        CourseDto c2Gold = createCourse(baseUrl, teacher2Token, "C2 Gold", SubscriptionPackage.GOLD);
        assertThat(c2Gold.companyId()).isEqualTo(2L);

        // 5. Company 2 Student CANNOT view or purchase Company 1's courses -> 403
        assertThat(sendGet(baseUrl + "/api/v1/courses/" + c1Gold.courseId(), student2Token).statusCode()).isEqualTo(403);
        assertThat(sendPost(baseUrl + "/api/v1/subscriptions/courses/" + c1Standalone.courseId(), student2Token, null).statusCode()).isEqualTo(403);

        // 6. Company 1 Student subscribes to Company 1's GOLD package
        HttpResponse<String> subResp = sendPost(baseUrl + "/api/v1/subscriptions/packages",
                student1Token, new SubscribePackageRequest(SubscriptionPackage.GOLD, 30));
        assertThat(subResp.statusCode()).isEqualTo(201);
        SubscriptionDto subscription = MAPPER.readValue(subResp.body(), SubscriptionDto.class);

        assertThat(subscription.userId()).isEqualTo(student1SubUuid);
        assertThat(subscription.companyId()).isEqualTo(1L);
        assertThat(subscription.activePackage()).isEqualTo(SubscriptionPackage.GOLD);
        assertThat(subscription.status()).isEqualTo(SubscriptionStatus.ACTIVE);

        // 7. Company 1 Student sees only Company 1's SILVER + GOLD courses (NOT C1 Platinum, NOT C1 Standalone, NOT C2 Gold)
        assertThat(getAccessibleCourses(baseUrl, student1Token))
                .extracting(CourseDto::courseId)
                .containsExactlyInAnyOrder(c1Silver.courseId(), c1Gold.courseId());

        // 8. Company 2 Student subscribes to Company 2's GOLD package -> sees ONLY Company 2's GOLD course
        assertThat(sendPost(baseUrl + "/api/v1/subscriptions/packages",
                student2Token, new SubscribePackageRequest(SubscriptionPackage.GOLD, 30)).statusCode()).isEqualTo(201);
        assertThat(getAccessibleCourses(baseUrl, student2Token))
                .extracting(CourseDto::courseId)
                .containsExactly(c2Gold.courseId());

        // 9. Company 1 Student purchases Company 1's standalone course
        assertThat(checkAccess(baseUrl, student1Token, c1Standalone.courseId())).isFalse();
        assertThat(sendPost(baseUrl + "/api/v1/subscriptions/courses/" + c1Standalone.courseId(),
                student1Token, null).statusCode()).isEqualTo(201);
        assertThat(checkAccess(baseUrl, student1Token, c1Standalone.courseId())).isTrue();
        assertThat(checkAccess(baseUrl, student1Token, c1Platinum.courseId())).isFalse();

        // 10. Cancel Company 1 Student's package -> standalone remains accessible
        assertThat(sendDelete(baseUrl + "/api/v1/subscriptions/packages", student1Token).statusCode()).isEqualTo(200);
        assertThat(getAccessibleCourses(baseUrl, student1Token))
                .extracting(CourseDto::courseId)
                .containsExactly(c1Standalone.courseId());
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
