package com.gurukul;

import com.gurukul.dto.AccessCheckResponse;
import com.gurukul.dto.CompanySubscriptionDto;
import com.gurukul.dto.CreateProductRequest;
import com.gurukul.dto.EnrollCompanyProductRequest;
import com.gurukul.dto.ProductDto;
import com.gurukul.dto.StudentSubscribePackageRequest;
import com.gurukul.dto.StudentSubscriptionDto;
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
 * End-to-end functional test for subscription-service using real Keycloak users
 * (Gurukul Admin, Company Admin, Company Student) and real MongoDB via Testcontainers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@DisplayName("End-to-End Subscription Functional Tests with Real Keycloak Users & MongoDB")
class SubscriptionE2EFunctionalTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MongoTemplate mongoTemplate;

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static String gurukulAdminToken;
    private static String company2AdminToken;
    private static String company2StudentToken;
    private static String company2StudentSub;

    @BeforeAll
    static void setUpKeycloakUsers(@Autowired GenericContainer<?> keycloakContainer) throws Exception {
        String kcBase = "http://" + keycloakContainer.getHost() + ":" + keycloakContainer.getMappedPort(8080);
        String adminToken = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "admin-cli", null, "admin", "admin");

        enableUnmanagedUserAttributes(kcBase, adminToken);
        createRealmRole(kcBase, adminToken, "GURUKUL_ADMIN");
        createRealmRole(kcBase, adminToken, "ADMIN");
        createRealmRole(kcBase, adminToken, "STUDENT");

        createDirectGrantClientWithCompanyMapper(kcBase, adminToken, "subscription-e2e-client");

        createUserWithRoleAndCompany(kcBase, adminToken, "gurukuladmin", "pass123", "GURUKUL_ADMIN", "1");
        createUserWithRoleAndCompany(kcBase, adminToken, "comp2admin", "pass123", "ADMIN", "2");
        company2StudentSub = createUserWithRoleAndCompany(kcBase, adminToken, "comp2student", "pass123", "STUDENT", "2");

        gurukulAdminToken = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "subscription-e2e-client", null, "gurukuladmin", "pass123");
        company2AdminToken = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "subscription-e2e-client", null, "comp2admin", "pass123");
        company2StudentToken = fetchToken(kcBase + "/realms/master/protocol/openid-connect/token",
                "subscription-e2e-client", null, "comp2student", "pass123");
    }

    @Test
    @DisplayName("Full E2E: Gurukul Admin creates product, Company 2 enrolls, Company 2 student subscribes")
    void fullEndToEndSubscriptionFlow() throws Exception {
        mongoTemplate.dropCollection("products");
        mongoTemplate.dropCollection("company_subscriptions");
        mongoTemplate.dropCollection("student_subscriptions");
        mongoTemplate.dropCollection("purchase_orders");

        String baseUrl = "http://localhost:" + port;

        // 1. Gurukul Admin creates COURSE product
        HttpResponse<String> prodResp = sendPost(baseUrl + "/api/v1/products", gurukulAdminToken,
                new CreateProductRequest("COURSE", "Course Product", "LMS Courses", new BigDecimal("199.00"), true));
        assertThat(prodResp.statusCode()).isEqualTo(201);
        ProductDto product = MAPPER.readValue(prodResp.body(), ProductDto.class);
        assertThat(product.productCode()).isEqualTo("COURSE");

        // 2. Company 2 Admin enrolls Company 2 in COURSE product
        HttpResponse<String> enrollResp = sendPost(baseUrl + "/api/v1/subscriptions/companies/enroll",
                company2AdminToken, new EnrollCompanyProductRequest("COURSE", 30));
        assertThat(enrollResp.statusCode()).isEqualTo(201);
        CompanySubscriptionDto compSub = MAPPER.readValue(enrollResp.body(), CompanySubscriptionDto.class);
        assertThat(compSub.companyId()).isEqualTo(2L);
        assertThat(compSub.status()).isEqualTo(SubscriptionStatus.ACTIVE);

        // 3. Company 2 Student subscribes to GOLD package under COURSE
        HttpResponse<String> stuResp = sendPost(baseUrl + "/api/v1/subscriptions/students/packages",
                company2StudentToken, new StudentSubscribePackageRequest("COURSE", SubscriptionPackage.GOLD, 30));
        assertThat(stuResp.statusCode()).isEqualTo(201);
        StudentSubscriptionDto stuSub = MAPPER.readValue(stuResp.body(), StudentSubscriptionDto.class);
        assertThat(stuSub.userId()).isEqualTo(company2StudentSub);
        assertThat(stuSub.companyId()).isEqualTo(2L);
        assertThat(stuSub.activePackage()).isEqualTo(SubscriptionPackage.GOLD);

        // 4. Verify item access check
        HttpResponse<String> accessResp = sendGet(
                baseUrl + "/api/v1/subscriptions/students/me/products/COURSE/items/course-101/access?itemPackage=SILVER",
                company2StudentToken);
        assertThat(accessResp.statusCode()).isEqualTo(200);
        assertThat(MAPPER.readValue(accessResp.body(), AccessCheckResponse.class).hasAccess()).isTrue();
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
