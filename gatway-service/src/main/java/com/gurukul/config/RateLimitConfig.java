package com.gurukul.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.Authentication;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.util.Map;

/**
 * Multi-tenant distributed Redis rate limiting configuration.
 * Isolates API traffic per tenant + user and protects auth/login endpoints per client IP.
 */
@Configuration
public class RateLimitConfig {

    private static final Logger log = LoggerFactory.getLogger(RateLimitConfig.class);

    @Value("${app.rate-limit.api.replenish-rate:100}")
    private int apiReplenishRate;

    @Value("${app.rate-limit.api.burst-capacity:200}")
    private int apiBurstCapacity;

    @Value("${app.rate-limit.auth.replenish-rate:5}")
    private int authReplenishRate;

    @Value("${app.rate-limit.auth.burst-capacity:15}")
    private int authBurstCapacity;

    @Primary
    @Bean("tenantUserKeyResolver")
    public KeyResolver tenantUserKeyResolver() {
        return exchange -> {
            String tenant = resolveTenant(exchange.getRequest());
            String clientIp = extractClientIp(exchange);
            return exchange.getPrincipal()
                    .map(Authentication.class::cast)
                    .map(Authentication::getName)
                    .defaultIfEmpty("anon:" + clientIp)
                    .map(user -> "tenant:" + tenant + ":user:" + user);
        };
    }

    @Bean("clientIpKeyResolver")
    public KeyResolver clientIpKeyResolver() {
        return exchange -> Mono.just("ip:" + extractClientIp(exchange));
    }

    @Primary
    @Bean("apiRateLimiter")
    public RedisRateLimiter apiRateLimiter() {
        return new ResilientRedisRateLimiter(apiReplenishRate, apiBurstCapacity, 1);
    }

    @Bean("authRateLimiter")
    public RedisRateLimiter authRateLimiter() {
        return new ResilientRedisRateLimiter(authReplenishRate, authBurstCapacity, 1);
    }

    private static String resolveTenant(ServerHttpRequest request) {
        String companyContext = request.getHeaders().getFirst("X-Company-Context");
        if (StringUtils.hasText(companyContext)) {
            return companyContext.trim();
        }
        String companyId = request.getHeaders().getFirst("X-Company-Id");
        if (StringUtils.hasText(companyId)) {
            return companyId.trim();
        }
        return "default";
    }

    public static String extractClientIp(ServerWebExchange exchange) {
        ServerHttpRequest request = exchange.getRequest();
        String cfIp = request.getHeaders().getFirst("CF-Connecting-IP");
        if (StringUtils.hasText(cfIp)) {
            return cfIp.trim();
        }
        String xff = request.getHeaders().getFirst("X-Forwarded-For");
        if (StringUtils.hasText(xff)) {
            int comma = xff.indexOf(',');
            return (comma > 0 ? xff.substring(0, comma) : xff).trim();
        }
        String realIp = request.getHeaders().getFirst("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return realIp.trim();
        }
        InetSocketAddress remoteAddress = request.getRemoteAddress();
        if (remoteAddress != null && remoteAddress.getAddress() != null) {
            return remoteAddress.getAddress().getHostAddress();
        }
        return "unknown";
    }

    /**
     * Fails open when Redis is unreachable so temporary cache outages do not block legitimate API traffic.
     */
    static final class ResilientRedisRateLimiter extends RedisRateLimiter {

        private static final Logger limiterLog = LoggerFactory.getLogger(ResilientRedisRateLimiter.class);

        ResilientRedisRateLimiter(int defaultReplenishRate, int defaultBurstCapacity, int defaultRequestedTokens) {
            super(defaultReplenishRate, defaultBurstCapacity, defaultRequestedTokens);
        }

        @Override
        public Mono<Response> isAllowed(String routeId, String id) {
            return super.isAllowed(routeId, id)
                    .onErrorResume(ex -> {
                        limiterLog.warn("RedisRateLimiter fail-open for route={} key={}: {}", routeId, id, ex.getMessage());
                        return Mono.just(new Response(true, Map.of("X-RateLimit-Fallback", "fail-open")));
                    });
        }
    }
}
