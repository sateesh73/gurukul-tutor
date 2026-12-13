package com.gurukul.web;

import com.gurukul.config.RedisTokenSecurityFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Gateway session endpoint allowing immediate JWT revocation in Redis on logout.
 */
@RestController
@RequestMapping("/api/v1/gateway/session")
public class AuthSessionController {

    private static final Logger log = LoggerFactory.getLogger(AuthSessionController.class);
    private final ReactiveStringRedisTemplate redisTemplate;

    public AuthSessionController(ReactiveStringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @PostMapping("/revoke")
    public Mono<ResponseEntity<Map<String, Object>>> revokeCurrentToken(@AuthenticationPrincipal Jwt jwt) {
        if (jwt == null) {
            return Mono.just(ResponseEntity.badRequest().body(Map.of("revoked", false)));
        }
        String tokenKey = RedisTokenSecurityFilter.resolveTokenKey(jwt);
        Duration ttl = Duration.ofMinutes(15);
        if (jwt.getExpiresAt() != null) {
            Duration remaining = Duration.between(Instant.now(), jwt.getExpiresAt());
            if (!remaining.isNegative() && !remaining.isZero()) {
                ttl = remaining;
            }
        }
        String revokedKey = RedisTokenSecurityFilter.REVOKED_KEY_PREFIX + tokenKey;
        String sessionKey = RedisTokenSecurityFilter.SESSION_KEY_PREFIX + tokenKey;

        return redisTemplate.opsForValue().set(revokedKey, "1", ttl)
                .then(redisTemplate.delete(sessionKey))
                .doOnSuccess(v -> log.info("Revoked JWT tokenKey={} sub={}", tokenKey, jwt.getSubject()))
                .thenReturn(ResponseEntity.ok(Map.<String, Object>of(
                        "revoked", true,
                        "tokenKey", tokenKey
                )))
                .onErrorResume(ex -> {
                    log.warn("Failed to persist token revocation in Redis: {}", ex.getMessage());
                    return Mono.just(ResponseEntity.ok(Map.<String, Object>of("revoked", false)));
                });
    }
}
