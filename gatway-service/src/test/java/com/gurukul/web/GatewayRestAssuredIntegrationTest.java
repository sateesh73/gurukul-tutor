package com.gurukul.web;

import com.gurukul.config.CorrelationLoggingFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.equalTo;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(GatewayRestAssuredIntegrationTest.TestReactiveJwtConfig.class)
class GatewayRestAssuredIntegrationTest {

    @LocalServerPort
    private int port;

    private RestAssuredApiClient client;
    private String token;

    @BeforeEach
    void setUp() {
        client = new RestAssuredApiClient(port);
        token = RestAssuredApiClient.tokenFor("sateesh", 1L, "ADMIN");
    }

    @Test
    void gatewayFallbackActuatorAndSessionRevokeEndpointsWorkViaRestAssured() {
        client.get("/actuator/health", null, Map.of())
                .then()
                .statusCode(200)
                .body("status", equalTo("UP"));

        client.get("/fallback/course-service", null,
                        Map.of(CorrelationLoggingFilter.CORRELATION_HEADER, "gw-ra-123"))
                .then()
                .statusCode(503)
                .body("error", equalTo("SERVICE_UNAVAILABLE"))
                .body("service", equalTo("course-service"))
                .body("correlationId", equalTo("gw-ra-123"));

        client.post("/api/v1/gateway/session/revoke", null, null, Map.of())
                .then()
                .statusCode(401);

        client.post("/api/v1/gateway/session/revoke", null, token, Map.of())
                .then()
                .statusCode(200);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestReactiveJwtConfig {

        @Bean
        @Primary
        ReactiveJwtDecoder restAssuredReactiveJwtDecoder() {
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
                return Mono.just(new Jwt(
                        token,
                        Instant.now(),
                        Instant.now().plusSeconds(3600),
                        Map.of("alg", "none"),
                        claims
                ));
            };
        }
    }
}
