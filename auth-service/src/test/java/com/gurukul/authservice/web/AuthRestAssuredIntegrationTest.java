package com.gurukul.authservice.web;

import com.gurukul.authservice.TestcontainersConfiguration;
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
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, AuthRestAssuredIntegrationTest.TestJwtConfig.class})
class AuthRestAssuredIntegrationTest {

    @LocalServerPort
    private int port;

    private RestAssuredApiClient client;
    private String adminToken;

    @BeforeEach
    void setUp() {
        client = new RestAssuredApiClient(port);
        adminToken = RestAssuredApiClient.tokenFor("sateesh", 1L, "GURUKUL_ADMIN", "ADMIN");
    }

    @Test
    void authMeRejectsUnauthenticatedAndReturnsProfileWithJwt() {
        client.get("/api/v1/auth/me")
                .then()
                .statusCode(401)
                .body("error", equalTo("UNAUTHORIZED"));

        client.get("/api/v1/auth/me", adminToken)
                .then()
                .statusCode(200)
                .body("username", equalTo("sateesh"))
                .body("access", equalTo("ADMIN"));
    }

    @Test
    void companyEndpointsCrudAndPaginationWorkEndToEnd() {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String code = "RA" + suffix;

        Integer companyId = client.post("/api/v1/companies",
                        Map.of("name", "RestAssured Academy " + suffix, "code", code),
                        adminToken)
                .then()
                .statusCode(201)
                .body("companyId", notNullValue())
                .body("code", equalTo(code))
                .extract()
                .path("companyId");

        client.get("/api/v1/companies", adminToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/companies/page?page=0&size=10", adminToken)
                .then()
                .statusCode(200)
                .body("content.size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/companies/" + companyId, adminToken)
                .then()
                .statusCode(200)
                .body("code", equalTo(code));

        client.put("/api/v1/companies/" + companyId,
                        Map.of("name", "Updated Academy " + suffix, "code", code),
                        adminToken)
                .then()
                .statusCode(200)
                .body("name", equalTo("Updated Academy " + suffix));

        client.delete("/api/v1/companies/" + companyId, adminToken)
                .then()
                .statusCode(204);
    }

    @Test
    void userEndpointsCrudSearchAndPaginationWorkEndToEnd() {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toLowerCase();
        String username = "ra_user_" + suffix;

        Integer userId = client.post("/api/v1/users",
                        Map.of(
                                "username", username,
                                "email", username + "@gurukul.com",
                                "password", "pass1234",
                                "companyId", 1L,
                                "access", "TEACHER"
                        ),
                        adminToken)
                .then()
                .statusCode(201)
                .body("userId", notNullValue())
                .body("username", equalTo(username))
                .extract()
                .path("userId");

        client.get("/api/v1/users", adminToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/users/page?page=0&size=10", adminToken)
                .then()
                .statusCode(200)
                .body("content.size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/users/" + userId, adminToken)
                .then()
                .statusCode(200)
                .body("username", equalTo(username));

        client.get("/api/v1/users/username/" + username, adminToken)
                .then()
                .statusCode(200)
                .body("email", equalTo(username + "@gurukul.com"));

        client.get("/api/v1/users/company/1", adminToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/users/company/1/page?page=0&size=10", adminToken)
                .then()
                .statusCode(200)
                .body("content.size()", greaterThanOrEqualTo(1));

        client.put("/api/v1/users/" + userId,
                        Map.of(
                                "username", username,
                                "email", "updated_" + username + "@gurukul.com",
                                "companyId", 1L,
                                "access", "ADMIN"
                        ),
                        adminToken)
                .then()
                .statusCode(200)
                .body("access", equalTo("ADMIN"));

        client.delete("/api/v1/users/" + userId, adminToken)
                .then()
                .statusCode(204);
    }

    @Test
    void contextSwitchAndAuditLogEndpointsWorkEndToEnd() {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Integer targetCompanyId = client.post("/api/v1/companies",
                        Map.of("name", "Switch Academy " + suffix, "code", "SW" + suffix),
                        adminToken)
                .then()
                .statusCode(201)
                .extract()
                .path("companyId");

        client.get("/api/v1/auth/context-switch", adminToken)
                .then()
                .statusCode(200)
                .body("activeCompanyId", notNullValue());

        client.post("/api/v1/auth/context-switch",
                        Map.of("companyId", targetCompanyId, "targetAccess", "TEACHER"),
                        adminToken)
                .then()
                .statusCode(200)
                .body("activeCompanyId", equalTo(targetCompanyId))
                .body("effectiveAccess", equalTo("TEACHER"));

        client.delete("/api/v1/auth/context-switch", adminToken)
                .then()
                .statusCode(200)
                .body("activeCompanyId", equalTo(1));

        client.get("/api/v1/audit-logs?limit=20", adminToken)
                .then()
                .statusCode(200);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestJwtConfig {

        @Bean
        @Primary
        JwtDecoder restAssuredJwtDecoder() {
            return token -> {
                String username = "sateesh";
                long companyId = 1L;
                List<String> roles = List.of("ADMIN");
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
                claims.put("email", username + "@gurukul.com");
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
