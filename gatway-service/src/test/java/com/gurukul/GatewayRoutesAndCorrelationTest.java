package com.gurukul;

import com.gurukul.config.CorrelationLoggingFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutesAndCorrelationTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private RouteLocator routeLocator;

    @Test
    void registersExpectedMicroserviceRoutes() {
        List<String> routeIds = routeLocator.getRoutes()
                .map(r -> r.getId())
                .collectList()
                .block();

        assertThat(routeIds).contains(
                "keycloak-auth",
                "auth-service",
                "course-service",
                "subscription-service",
                "quiz-service",
                "resource-service"
        );
    }

    @Test
    void fallbackEndpointReturnsStructured503WithCorrelationId() {
        WebTestClient client = WebTestClient.bindToApplicationContext(context).build();
        client.get()
                .uri("/fallback/course-service")
                .header(CorrelationLoggingFilter.CORRELATION_HEADER, "trace-abc-123")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.error").isEqualTo("SERVICE_UNAVAILABLE")
                .jsonPath("$.service").isEqualTo("course-service")
                .jsonPath("$.correlationId").isEqualTo("trace-abc-123");
    }
}
