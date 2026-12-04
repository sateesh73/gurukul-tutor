package com.gurukul.client;

import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.security.CorrelationIdFilter;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

/**
 * Synchronous REST client for querying B2B/B2C entitlements from subscription-service.
 * Forwards the caller's Bearer JWT over the internal Docker network.
 */
@Slf4j
@Component
public class SubscriptionClient {

    private final RestClient restClient;
    private final boolean enforcementEnabled;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Autowired
    public SubscriptionClient(
            @Value("${app.subscription.base-url:http://localhost:8042}") String baseUrl,
            @Value("${app.subscription.enforcement-enabled:true}") boolean enforcementEnabled,
            @Autowired(required = false) CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
        this.enforcementEnabled = enforcementEnabled;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    SubscriptionClient(RestClient.Builder restClientBuilder, String baseUrl, boolean enforcementEnabled) {
        this(restClientBuilder, baseUrl, enforcementEnabled, null);
    }

    SubscriptionClient(RestClient.Builder restClientBuilder, String baseUrl, boolean enforcementEnabled,
                       CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.enforcementEnabled = enforcementEnabled;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    public void requireCompanyCourseProductActive() {
        if (!enforcementEnabled) {
            return;
        }
        String token = resolveCurrentJwtToken();
        if (token == null) {
            throw new AccessDeniedException("Authentication token is required to verify company COURSE subscription.");
        }
        String corrId = MDC.get(CorrelationIdFilter.MDC_KEY);
        CompanyProductStatusResponse res = executeWithBreaker(() -> {
            var spec = restClient.get()
                    .uri("/api/v1/subscriptions/companies/me/products/COURSE/active")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            if (corrId != null) {
                spec = spec.header(CorrelationIdFilter.CORRELATION_HEADER, corrId);
            }
            return spec.retrieve().body(CompanyProductStatusResponse.class);
        }, "Unable to verify company COURSE product subscription.", corrId);

        if (res == null || !res.active()) {
            throw new AccessDeniedException(
                    "Company does not have an active COURSE product subscription.");
        }
    }

    public void requireStudentCourseAccess(String courseId, SubscriptionPackage itemPackage) {
        if (!enforcementEnabled) {
            return;
        }
        String token = resolveCurrentJwtToken();
        if (token == null) {
            throw new AccessDeniedException("Authentication token is required to verify company COURSE subscription.");
        }
        String pkg = itemPackage != null ? itemPackage.name() : "NONE";
        String corrId = MDC.get(CorrelationIdFilter.MDC_KEY);
        AccessCheckResponse res = executeWithBreaker(() -> {
            var spec = restClient.get()
                    .uri("/api/v1/subscriptions/students/me/products/COURSE/items/{courseId}/access?itemPackage={pkg}",
                            courseId, pkg)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            if (corrId != null) {
                spec = spec.header(CorrelationIdFilter.CORRELATION_HEADER, corrId);
            }
            return spec.retrieve().body(AccessCheckResponse.class);
        }, "Unable to verify student course entitlement.", corrId);

        if (res == null || !res.hasAccess()) {
            throw new AccessDeniedException(
                    "Active subscription or course purchase required to access this lesson.");
        }
    }

    private <T> T executeWithBreaker(java.util.function.Supplier<T> call, String failureMessage, String corrId) {
        if (circuitBreakerFactory == null) {
            try {
                return call.get();
            } catch (RestClientException ex) {
                log.error("[corrId={}] DOWNSTREAM_UNAVAILABLE targetService=subscription-service reason={}",
                        corrId != null ? corrId : "none", ex.getMessage());
                throw new AccessDeniedException(failureMessage);
            }
        }
        return circuitBreakerFactory.create("subscription-service").run(
                call::get,
                throwable -> {
                    if (throwable instanceof AccessDeniedException ade) {
                        throw ade;
                    }
                    log.error("[corrId={}] DOWNSTREAM_CIRCUIT_FALLBACK targetService=subscription-service reason={}",
                            corrId != null ? corrId : "none", throwable.getMessage());
                    throw new AccessDeniedException(failureMessage);
                }
        );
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

    record CompanyProductStatusResponse(Long companyId, String productCode, boolean active) {
    }

    record AccessCheckResponse(String productCode, String itemId, boolean hasAccess) {
    }
}
