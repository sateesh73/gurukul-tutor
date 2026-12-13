package com.gurukul.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Validates active JWT sessions against Redis revocation list and caches verified user claims
 * at the gateway edge so downstream services never hit auth-service DB for token checks.
 */
@Component
public class RedisTokenSecurityFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RedisTokenSecurityFilter.class);

    public static final String REVOKED_KEY_PREFIX = "auth:revoked:";
    public static final String SESSION_KEY_PREFIX = "auth:session:";
    private static final Duration MAX_SESSION_CACHE_TTL = Duration.ofMinutes(5);

    private final ReactiveStringRedisTemplate redisTemplate;

    public RedisTokenSecurityFilter(ReactiveStringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 50;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (!path.startsWith("/api/")) {
            return chain.filter(exchange);
        }

        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(JwtAuthenticationToken::getToken)
                .flatMap(jwt -> handleJwt(exchange, chain, jwt).thenReturn(Boolean.TRUE))
                .switchIfEmpty(Mono.defer(() -> chain.filter(exchange).thenReturn(Boolean.FALSE)))
                .then();
    }

    private Mono<Void> handleJwt(ServerWebExchange exchange, GatewayFilterChain chain, Jwt jwt) {
        String tokenKey = resolveTokenKey(jwt);
        String revokedKey = REVOKED_KEY_PREFIX + tokenKey;

        return redisTemplate.hasKey(revokedKey)
                .onErrorResume(ex -> {
                    log.warn("Redis unavailable in RedisTokenSecurityFilter (fail-open): {}", ex.getMessage());
                    return Mono.just(false);
                })
                .flatMap(isRevoked -> {
                    if (Boolean.TRUE.equals(isRevoked)) {
                        log.warn("Rejected revoked JWT tokenKey={} sub={}", tokenKey, jwt.getSubject());
                        return writeUnauthorized(exchange);
                    }
                    String username = resolveUsername(jwt);
                    String companyId = jwt.getClaimAsString("company_id");
                    ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                            .header("X-Auth-Verified", "true")
                            .header("X-Authenticated-User", username)
                            .headers(h -> {
                                if (StringUtils.hasText(companyId)) {
                                    h.set("X-Company-Id", companyId);
                                }
                            })
                            .build();

                    Duration ttl = computeCacheTtl(jwt);
                    String sessionKey = SESSION_KEY_PREFIX + tokenKey;
                    return redisTemplate.opsForValue()
                            .setIfAbsent(sessionKey, username, ttl)
                            .onErrorResume(ex -> Mono.just(false))
                            .then(chain.filter(exchange.mutate().request(mutatedRequest).build()));
                });
    }

    public static String resolveTokenKey(Jwt jwt) {
        if (StringUtils.hasText(jwt.getId())) {
            return jwt.getId();
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(jwt.getTokenValue().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 12);
        } catch (NoSuchAlgorithmException ex) {
            return String.valueOf(jwt.getTokenValue().hashCode());
        }
    }

    public static Duration computeCacheTtl(Jwt jwt) {
        Instant expiresAt = jwt.getExpiresAt();
        if (expiresAt == null) {
            return MAX_SESSION_CACHE_TTL;
        }
        Duration remaining = Duration.between(Instant.now(), expiresAt);
        if (remaining.isNegative() || remaining.isZero()) {
            return Duration.ofSeconds(1);
        }
        return remaining.compareTo(MAX_SESSION_CACHE_TTL) < 0 ? remaining : MAX_SESSION_CACHE_TTL;
    }

    private static String resolveUsername(Jwt jwt) {
        String preferred = jwt.getClaimAsString("preferred_username");
        if (StringUtils.hasText(preferred)) {
            return preferred;
        }
        return StringUtils.hasText(jwt.getSubject()) ? jwt.getSubject() : "unknown";
    }

    private static Mono<Void> writeUnauthorized(ServerWebExchange exchange) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"error\":\"TOKEN_REVOKED\",\"message\":\"Session has been revoked.\"}";
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }
}
