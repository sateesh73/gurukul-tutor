package com.gurukul.chat;

import com.gurukul.util.CorrelationUtils;
import com.gurukul.util.SlugUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * REST client for optional self-hosted Rocket.Chat server integration with CircuitBreaker fallback.
 */
@Slf4j
@Component
class RocketChatClient {

    private final RestClient restClient;
    private final boolean enabled;
    private final String publicUrl;
    private final String adminUserId;
    private final String adminToken;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Autowired
    RocketChatClient(
            @Value("${app.rocketchat.enabled:false}") boolean enabled,
            @Value("${app.rocketchat.base-url:http://localhost:3001}") String baseUrl,
            @Value("${app.rocketchat.public-url:http://localhost:3001}") String publicUrl,
            @Value("${app.rocketchat.admin-user-id:}") String adminUserId,
            @Value("${app.rocketchat.admin-token:}") String adminToken,
            @Autowired(required = false) CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl + "/api/v1")
                .requestFactory(factory)
                .build();
        this.enabled = enabled;
        this.publicUrl = publicUrl;
        this.adminUserId = adminUserId;
        this.adminToken = adminToken;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    boolean isConfigured() {
        return enabled && StringUtils.hasText(adminUserId) && StringUtils.hasText(adminToken);
    }

    String getPublicUrl() {
        return publicUrl;
    }

    Optional<String> createOrGetLoginToken(String username, String email, String name, boolean isStaff) {
        if (!isConfigured() || !StringUtils.hasText(username)) {
            return Optional.empty();
        }
        return runWithBreaker(() -> {
            // Ensure user exists (ignore conflict if already provisioned)
            try {
                restClient.post()
                        .uri("/users.create")
                        .header("X-Auth-Token", adminToken)
                        .header("X-User-Id", adminUserId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "name", StringUtils.hasText(name) ? name : username,
                                "email", StringUtils.hasText(email) ? email : username + "@gurukul.local",
                                "username", username,
                                "password", UUID.randomUUID().toString(),
                                "roles", isStaff ? List.of("user", "moderator") : List.of("user")
                        ))
                        .retrieve()
                        .toBodilessEntity();
            } catch (Exception ignored) {
                // User already exists in Rocket.Chat
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> tokenResp = restClient.post()
                    .uri("/users.createToken")
                    .header("X-Auth-Token", adminToken)
                    .header("X-User-Id", adminUserId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("username", username))
                    .retrieve()
                    .body(Map.class);
            if (tokenResp != null && tokenResp.get("data") instanceof Map<?, ?> data) {
                Object authToken = data.get("authToken");
                if (authToken instanceof String s && StringUtils.hasText(s)) {
                    return Optional.of(s);
                }
            }
            return Optional.<String>empty();
        }, "createOrGetLoginToken");
    }

    Optional<String> createPrivateGroup(String groupName, List<String> members) {
        if (!isConfigured() || !StringUtils.hasText(groupName)) {
            return Optional.empty();
        }
        return runWithBreaker(() -> {
            String slug = SlugUtils.toSlug(groupName, "study-group");
            @SuppressWarnings("unchecked")
            Map<String, Object> resp = restClient.post()
                    .uri("/groups.create")
                    .header("X-Auth-Token", adminToken)
                    .header("X-User-Id", adminUserId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("name", slug, "members", members != null ? members : List.of()))
                    .retrieve()
                    .body(Map.class);
            if (resp != null && resp.get("group") instanceof Map<?, ?> group) {
                Object id = group.get("_id");
                if (id instanceof String s) {
                    return Optional.of(s);
                }
            }
            return Optional.<String>empty();
        }, "createPrivateGroup");
    }

    void postMessage(String rocketRoomId, String text) {
        if (!isConfigured() || !StringUtils.hasText(rocketRoomId) || !StringUtils.hasText(text)) {
            return;
        }
        runWithBreaker(() -> {
            restClient.post()
                    .uri("/chat.postMessage")
                    .header("X-Auth-Token", adminToken)
                    .header("X-User-Id", adminUserId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("roomId", rocketRoomId, "text", text))
                    .retrieve()
                    .toBodilessEntity();
            return Optional.empty();
        }, "postMessage");
    }

    private <T> Optional<T> runWithBreaker(java.util.function.Supplier<Optional<T>> call, String op) {
        String corrId = CorrelationUtils.currentOrNone();
        if (circuitBreakerFactory == null) {
            try {
                return call.get();
            } catch (Exception ex) {
                log.warn("[corrId={}] ROCKETCHAT_UNAVAILABLE op={} reason={}", corrId, op, ex.getMessage());
                return Optional.empty();
            }
        }
        return circuitBreakerFactory.create("rocketchat").run(
                call::get,
                throwable -> {
                    log.warn("[corrId={}] ROCKETCHAT_CIRCUIT_FALLBACK op={} reason={}", corrId, op, throwable.getMessage());
                    return Optional.empty();
                }
        );
    }
}
