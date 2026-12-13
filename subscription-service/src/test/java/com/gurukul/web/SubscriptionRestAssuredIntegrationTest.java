package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.dto.CreateProductRequest;
import com.gurukul.dto.EnrollCompanyProductRequest;
import com.gurukul.dto.StudentPurchaseItemRequest;
import com.gurukul.dto.StudentSubscribePackageRequest;
import com.gurukul.dto.SubscriptionPackage;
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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, SubscriptionRestAssuredIntegrationTest.TestJwtConfig.class})
class SubscriptionRestAssuredIntegrationTest {

    @LocalServerPort
    private int port;

    private RestAssuredApiClient client;
    private String gurukulAdminToken;
    private String companyAdminToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        client = new RestAssuredApiClient(port);
        gurukulAdminToken = RestAssuredApiClient.tokenFor("sateesh", 1L, "GURUKUL_ADMIN", "ADMIN");
        companyAdminToken = RestAssuredApiClient.tokenFor("comp2admin", 2L, "ADMIN");
        studentToken = RestAssuredApiClient.tokenFor("student2", 2L, "STUDENT");
    }

    @Test
    void productAndSubscriptionEndpointsWorkEndToEnd() {
        client.get("/api/v1/products", null)
                .then()
                .statusCode(401);

        // 1. Create & update product
        client.post("/api/v1/products",
                        new CreateProductRequest("COURSE", "Course Product", "LMS Courses", new BigDecimal("199.00"), true),
                        gurukulAdminToken)
                .then()
                .statusCode(201)
                .body("productCode", equalTo("COURSE"));

        client.put("/api/v1/products/COURSE",
                        new CreateProductRequest("COURSE", "Course Product Pro", "Updated LMS", new BigDecimal("249.00"), true),
                        gurukulAdminToken)
                .then()
                .statusCode(200)
                .body("name", equalTo("Course Product Pro"));

        client.get("/api/v1/products", studentToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        // 2. Company enrollment & status checks
        client.post("/api/v1/subscriptions/companies/enroll",
                        new EnrollCompanyProductRequest("COURSE", 30),
                        companyAdminToken)
                .then()
                .statusCode(201)
                .body("companyId", equalTo(2))
                .body("status", equalTo("ACTIVE"));

        client.get("/api/v1/subscriptions/companies/me", companyAdminToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/subscriptions/companies/me/products/COURSE/active", studentToken)
                .then()
                .statusCode(200)
                .body("active", equalTo(true));

        client.get("/api/v1/subscriptions/admin/companies/2", gurukulAdminToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        // 3. Student package & item purchases + access + orders
        client.post("/api/v1/subscriptions/students/packages",
                        new StudentSubscribePackageRequest("COURSE", SubscriptionPackage.GOLD, 30),
                        studentToken)
                .then()
                .statusCode(201)
                .body("activePackage", equalTo("GOLD"));

        client.post("/api/v1/subscriptions/students/items",
                        new StudentPurchaseItemRequest("COURSE", "course-item-1", new BigDecimal("29.99")),
                        studentToken)
                .then()
                .statusCode(201);

        client.get("/api/v1/subscriptions/students/me", studentToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        client.get("/api/v1/subscriptions/students/me/products/COURSE/items/course-item-1/access?itemPackage=SILVER",
                        studentToken)
                .then()
                .statusCode(200)
                .body("hasAccess", equalTo(true));

        client.get("/api/v1/subscriptions/me/orders", studentToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        // 4. Cancellations
        client.delete("/api/v1/subscriptions/students/products/COURSE/package", studentToken)
                .then()
                .statusCode(200);

        client.delete("/api/v1/subscriptions/companies/products/COURSE",
                        RestAssuredApiClient.tokenFor("gadmin2", 2L, "GURUKUL_ADMIN", "ADMIN"))
                .then()
                .statusCode(200)
                .body("status", equalTo("CANCELLED"));

        client.delete("/api/v1/subscriptions/admin/companies/2/products/COURSE", gurukulAdminToken)
                .then()
                .statusCode(200)
                .body("status", equalTo("CANCELLED"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestJwtConfig {

        @Bean
        @Primary
        JwtDecoder restAssuredSubscriptionJwtDecoder() {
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
