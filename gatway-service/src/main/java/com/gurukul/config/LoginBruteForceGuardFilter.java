package com.gurukul.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;

/**
 * Edge bot & brute-force login guard using Redis counters and IP cooldowns.
 * Rejects blocked IPs and bot-like token requests in sub-millisecond time at the gateway
 * before they can queue into Keycloak or auth-service.
 */
@Component
public class LoginBruteForceGuardFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(LoginBruteForceGuardFilter.class);

    static final String BLOCK_KEY_PREFIX = "bot:block:ip:";
    static final String FAIL_KEY_PREFIX = "bot:fail:ip:";

    private final ReactiveStringRedisTemplate redisTemplate;

    @Value("${app.security.bot-guard.enabled:true}")
    private boolean enabled;

    @Value("${app.security.bot-guard.require-user-agent:true}")
    private boolean requireUserAgent;

    @Value("${app.security.bot-guard.max-failures:8}")
    private long maxFailures;

    @Value("${app.security.bot-guard.window-seconds:120}")
    private long windowSeconds;

    @Value("${app.security.bot-guard.block-seconds:300}")
    private long blockSeconds;

    public LoginBruteForceGuardFilter(ReactiveStringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!enabled || !isAuthAttempt(exchange)) {
            return chain.filter(exchange);
        }

        String path = exchange.getRequest().getURI().getPath();
        String clientIp = RateLimitConfig.extractClientIp(exchange);

        if (requireUserAgent && !hasValidUserAgent(exchange)) {
            log.warn("Blocked auth request with missing/suspicious User-Agent ip={} path={}", clientIp, path);
            return writeTooManyRequests(exchange, "Missing or invalid client User-Agent.", 30);
        }

        String blockKey = BLOCK_KEY_PREFIX + clientIp;
        return redisTemplate.opsForValue().get(blockKey)
                .hasElement()
                .onErrorResume(ex -> {
                    log.warn("Redis unavailable in LoginBruteForceGuardFilter (fail-open) ip={}: {}", clientIp, ex.getMessage());
                    return Mono.just(false);
                })
                .flatMap(isBlocked -> {
                    if (Boolean.TRUE.equals(isBlocked)) {
                        log.warn("Rejected blocked IP at gateway edge ip={} path={}", clientIp, path);
                        return writeTooManyRequests(exchange,
                                "Too many failed login attempts. Please retry later.",
                                blockSeconds);
                    }
                    return chain.filter(exchange)
                            .doFinally(signal -> recordAuthOutcome(exchange, clientIp, path)
                                    .subscribe(
                                            unused -> {},
                                            ex -> log.warn("Failed to record auth outcome in Redis: {}", ex.getMessage())
                                    ));
                });
    }

    private Mono<Void> recordAuthOutcome(ServerWebExchange exchange, String clientIp, String path) {
        var status = exchange.getResponse().getStatusCode();
        if (status == null) {
            return Mono.empty();
        }
        int code = status.value();
        String failKey = FAIL_KEY_PREFIX + clientIp;

        if (code == HttpStatus.OK.value() || code == HttpStatus.CREATED.value()) {
            return redisTemplate.delete(failKey)
                    .onErrorResume(ex -> Mono.empty())
                    .then();
        }

        if (code == HttpStatus.UNAUTHORIZED.value() || code == HttpStatus.BAD_REQUEST.value()) {
            return redisTemplate.opsForValue().increment(failKey)
                    .flatMap(count -> {
                        Mono<Boolean> expireMono = count == 1L
                                ? redisTemplate.expire(failKey, Duration.ofSeconds(windowSeconds))
                                : Mono.just(true);
                        if (count >= maxFailures) {
                            log.warn("Brute-force threshold reached ({}/{}). Blocking ip={} for {}s path={}",
                                    count, maxFailures, clientIp, blockSeconds, path);
                            return expireMono.then(
                                    redisTemplate.opsForValue()
                                            .set(BLOCK_KEY_PREFIX + clientIp, "1", Duration.ofSeconds(blockSeconds))
                                            .doOnNext(ok -> log.info("Redis blockKey set={} ok={}", BLOCK_KEY_PREFIX + clientIp, ok))
                            ).then();
                        }
                        return expireMono.then();
                    })
                    .onErrorResume(ex -> {
                        log.warn("Failed to record auth failure in Redis: {}", ex.toString(), ex);
                        return Mono.empty();
                    });
        }
        return Mono.empty();
    }

    private static boolean isAuthAttempt(ServerWebExchange exchange) {
        if (exchange.getRequest().getMethod() != HttpMethod.POST) {
            return false;
        }
        String path = exchange.getRequest().getURI().getPath();
        return path.contains("/protocol/openid-connect/token")
                || path.contains("/login-actions/")
                || path.startsWith("/api/v1/auth/");
    }

    private static boolean hasValidUserAgent(ServerWebExchange exchange) {
        String ua = exchange.getRequest().getHeaders().getFirst("User-Agent");
        if (!StringUtils.hasText(ua)) {
            return false;
        }
        String lower = ua.toLowerCase(Locale.ROOT);
        return !lower.contains("sqlmap")
                && !lower.contains("nikto")
                && !lower.contains("masscan")
                && !lower.contains("hydra");
    }

    private static Mono<Void> writeTooManyRequests(ServerWebExchange exchange, String message, long retryAfterSeconds) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set("Retry-After", String.valueOf(retryAfterSeconds));
        String corrId = exchange.getRequest().getHeaders().getFirst(CorrelationLoggingFilter.CORRELATION_HEADER);
        String body = String.format(
                "{\"error\":\"TOO_MANY_REQUESTS\",\"message\":\"%s\",\"retryAfterSeconds\":%d,\"correlationId\":\"%s\"}",
                message, retryAfterSeconds, corrId != null ? corrId : "none"
        );
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }
}
