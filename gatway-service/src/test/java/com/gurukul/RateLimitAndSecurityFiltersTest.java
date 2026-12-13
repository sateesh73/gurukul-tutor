package com.gurukul;

import com.gurukul.config.LoginBruteForceGuardFilter;
import com.gurukul.config.RateLimitConfig;
import com.gurukul.config.RedisTokenSecurityFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RateLimitAndSecurityFiltersTest {

    private ReactiveStringRedisTemplate redisTemplate;
    private ReactiveValueOperations<String, String> valueOps;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redisTemplate = mock(ReactiveStringRedisTemplate.class);
        valueOps = mock(ReactiveValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
    }

    @Test
    void rateLimitKeyResolversExtractTenantUserAndClientIp() {
        RateLimitConfig config = new RateLimitConfig();

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/courses")
                        .header("X-Company-Context", "acme-corp")
                        .header("X-Forwarded-For", "203.0.113.42, 10.0.0.1")
                        .build()
        );

        StepVerifier.create(config.clientIpKeyResolver().resolve(exchange))
                .expectNext("ip:203.0.113.42")
                .verifyComplete();

        StepVerifier.create(config.tenantUserKeyResolver().resolve(exchange))
                .expectNext("tenant:acme-corp:user:anon:203.0.113.42")
                .verifyComplete();
    }

    @Test
    void bruteForceGuardBlocksMissingUserAgentOnTokenEndpoint() {
        LoginBruteForceGuardFilter filter = new LoginBruteForceGuardFilter(redisTemplate);
        ReflectionTestUtils.setField(filter, "enabled", true);
        ReflectionTestUtils.setField(filter, "requireUserAgent", true);

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/realms/gurukul/protocol/openid-connect/token")
                        .header("X-Real-IP", "198.51.100.10")
                        .build()
        );
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(exchange.getResponse().getHeaders().getFirst("Retry-After")).isEqualTo("30");
        verify(chain, never()).filter(any());
    }

    @Test
    void bruteForceGuardRejectsBlockedIpImmediately() {
        LoginBruteForceGuardFilter filter = new LoginBruteForceGuardFilter(redisTemplate);
        ReflectionTestUtils.setField(filter, "enabled", true);
        ReflectionTestUtils.setField(filter, "requireUserAgent", true);
        ReflectionTestUtils.setField(filter, "blockSeconds", 300L);

        when(valueOps.get("bot:block:ip:198.51.100.99")).thenReturn(Mono.just("1"));

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/realms/gurukul/protocol/openid-connect/token")
                        .header("User-Agent", "Mozilla/5.0")
                        .header("X-Real-IP", "198.51.100.99")
                        .build()
        );
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(exchange.getResponse().getHeaders().getFirst("Retry-After")).isEqualTo("300");
        verify(chain, never()).filter(any());
    }

    @Test
    void bruteForceGuardIncrementsFailuresAndBlocksAtThreshold() {
        LoginBruteForceGuardFilter filter = new LoginBruteForceGuardFilter(redisTemplate);
        ReflectionTestUtils.setField(filter, "enabled", true);
        ReflectionTestUtils.setField(filter, "requireUserAgent", true);
        ReflectionTestUtils.setField(filter, "maxFailures", 3L);
        ReflectionTestUtils.setField(filter, "windowSeconds", 120L);
        ReflectionTestUtils.setField(filter, "blockSeconds", 300L);

        when(valueOps.get("bot:block:ip:198.51.100.55")).thenReturn(Mono.empty());
        when(valueOps.increment("bot:fail:ip:198.51.100.55")).thenReturn(Mono.just(3L));
        when(valueOps.set(eq("bot:block:ip:198.51.100.55"), eq("1"), any(Duration.class))).thenReturn(Mono.just(true));

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/auth/login")
                        .header("User-Agent", "TestClient/1.0")
                        .header("X-Real-IP", "198.51.100.55")
                        .build()
        );
        GatewayFilterChain chain = ex -> {
            ex.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        verify(valueOps).set(eq("bot:block:ip:198.51.100.55"), eq("1"), eq(Duration.ofSeconds(300)));
    }

    @Test
    void redisTokenSecurityFilterRejectsRevokedJwt() {
        RedisTokenSecurityFilter filter = new RedisTokenSecurityFilter(redisTemplate);
        Jwt jwt = new Jwt(
                "token-val",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                Map.of("jti", "jti-123", "sub", "user-1", "preferred_username", "alice")
        );
        when(redisTemplate.hasKey("auth:revoked:jti-123")).thenReturn(Mono.just(true));

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/courses").build()
        );
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        Mono<Void> result = filter.filter(exchange, chain)
                .contextWrite(ReactiveSecurityContextHolder.withSecurityContext(
                        Mono.just(new SecurityContextImpl(new JwtAuthenticationToken(jwt)))
                ));

        StepVerifier.create(result).verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void redisTokenSecurityFilterForwardsVerifiedHeadersAndCachesSession() {
        RedisTokenSecurityFilter filter = new RedisTokenSecurityFilter(redisTemplate);
        Jwt jwt = new Jwt(
                "token-val",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                Map.of("jti", "jti-ok", "sub", "user-2", "preferred_username", "bob", "company_id", "42")
        );
        when(redisTemplate.hasKey("auth:revoked:jti-ok")).thenReturn(Mono.just(false));
        when(valueOps.setIfAbsent(eq("auth:session:jti-ok"), eq("bob"), any(Duration.class)))
                .thenReturn(Mono.just(true));

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/courses").build()
        );
        final String[] verifiedHeader = new String[3];
        GatewayFilterChain chain = ex -> {
            verifiedHeader[0] = ex.getRequest().getHeaders().getFirst("X-Auth-Verified");
            verifiedHeader[1] = ex.getRequest().getHeaders().getFirst("X-Authenticated-User");
            verifiedHeader[2] = ex.getRequest().getHeaders().getFirst("X-Company-Id");
            return Mono.empty();
        };

        Mono<Void> result = filter.filter(exchange, chain)
                .contextWrite(ReactiveSecurityContextHolder.withSecurityContext(
                        Mono.just(new SecurityContextImpl(new JwtAuthenticationToken(jwt)))
                ));

        StepVerifier.create(result).verifyComplete();

        assertThat(verifiedHeader[0]).isEqualTo("true");
        assertThat(verifiedHeader[1]).isEqualTo("bob");
        assertThat(verifiedHeader[2]).isEqualTo("42");
        verify(valueOps).setIfAbsent(eq("auth:session:jti-ok"), eq("bob"), any(Duration.class));
    }
}
