package com.gurukul.client;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class SubscriptionClientCircuitBreakerTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void opensCircuitAfterDownstreamFailuresAndFastFailsSubsequentCalls() {
        Jwt jwt = new Jwt("test-token", Instant.now(), Instant.now().plusSeconds(300),
                Map.of("alg", "none"), Map.of("sub", "u1"));
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(jwt, jwt));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        CircuitBreakerRegistry cbRegistry = CircuitBreakerRegistry.of(
                CircuitBreakerConfig.custom()
                        .slidingWindowSize(2)
                        .minimumNumberOfCalls(2)
                        .failureRateThreshold(50)
                        .build()
        );
        Resilience4JCircuitBreakerFactory cbFactory = new Resilience4JCircuitBreakerFactory(
                cbRegistry, TimeLimiterRegistry.ofDefaults(), null);
        cbFactory.configureDefault(id -> new Resilience4JConfigBuilder(id)
                .circuitBreakerConfig(cbRegistry.getDefaultConfig())
                .build());

        SubscriptionClient client = new SubscriptionClient(builder, "http://subscription-service:8042", true, cbFactory);

        // Expect exactly 2 HTTP calls that fail with 503
        server.expect(requestTo("http://subscription-service:8042/api/v1/subscriptions/companies/me/products/NOTES/active"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo("http://subscription-service:8042/api/v1/subscriptions/companies/me/products/NOTES/active"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThrows(AccessDeniedException.class, () -> client.requireCompanyProductActive("NOTES"));
        assertThrows(AccessDeniedException.class, () -> client.requireCompanyProductActive("NOTES"));

        // Circuit breaker should now be OPEN
        CircuitBreaker breaker = cbRegistry.circuitBreaker("subscription-service");
        assertEquals(CircuitBreaker.State.OPEN, breaker.getState());

        // 3rd call must fast-fail via circuit breaker WITHOUT making a 3rd HTTP request
        assertThrows(AccessDeniedException.class, () -> client.requireCompanyProductActive("NOTES"));
        server.verify();
    }
}
