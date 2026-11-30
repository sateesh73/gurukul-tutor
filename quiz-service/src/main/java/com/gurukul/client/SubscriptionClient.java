package com.gurukul.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

/**
 * Synchronous REST client for checking student COURSE entitlement in subscription-service
 * before starting attempts on course-linked quizzes. Fails closed when JWT is missing.
 */
@Slf4j
@Component
public class SubscriptionClient {

    private final RestClient restClient;
    private final boolean enforcementEnabled;

    @Autowired
    public SubscriptionClient(
            @Value("${app.subscription.base-url:http://localhost:8042}") String baseUrl,
            @Value("${app.subscription.enforcement-enabled:true}") boolean enforcementEnabled) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
        this.enforcementEnabled = enforcementEnabled;
    }

    SubscriptionClient(RestClient.Builder restClientBuilder, String baseUrl, boolean enforcementEnabled) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.enforcementEnabled = enforcementEnabled;
    }

    public void requireStudentCourseAccess(String courseId, String itemPackage) {
        if (!enforcementEnabled || !StringUtils.hasText(courseId)) {
            return;
        }
        String token = resolveCurrentJwtToken();
        if (token == null) {
            throw new AccessDeniedException("Authentication token is required to verify course quiz entitlement.");
        }
        String pkg = StringUtils.hasText(itemPackage) ? itemPackage.trim().toUpperCase() : "NONE";
        try {
            AccessCheckResponse res = restClient.get()
                    .uri("/api/v1/subscriptions/students/me/products/COURSE/items/{courseId}/access?itemPackage={pkg}",
                            courseId, pkg)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(AccessCheckResponse.class);
            if (res == null || !res.hasAccess()) {
                throw new AccessDeniedException(
                        "Active course subscription or purchase required to attempt this course quiz.");
            }
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (RestClientException ex) {
            log.warn("subscription-service course quiz check failed: {}", ex.getMessage());
            throw new AccessDeniedException(
                    "Unable to verify student course entitlement for quiz.");
        }
    }

    private String resolveCurrentJwtToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return null;
        }
        if (auth.getCredentials() instanceof Jwt jwt) {
            return jwt.getTokenValue();
        }
        if (auth.getPrincipal() instanceof Jwt jwt) {
            return jwt.getTokenValue();
        }
        return null;
    }

    record AccessCheckResponse(String productCode, String itemId, boolean hasAccess) {
    }
}
