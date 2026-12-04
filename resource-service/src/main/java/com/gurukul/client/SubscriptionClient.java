package com.gurukul.client;

import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.security.CorrelationIdFilter;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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
 * Synchronous REST client for verifying B2B/B2C resource entitlements with subscription-service.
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

    public void requireCompanyProductActive(String productCode) {
        if (!enforcementEnabled) {
            return;
        }
        String token = resolveCurrentJwtToken();
        if (token == null) {
            throw new AccessDeniedException("Authentication token is required to verify subscription.");
        }
        try {
            var spec = restClient.get()
                    .uri("/api/v1/subscriptions/companies/me/products/{code}/active", productCode)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            String corrId = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (corrId != null) {
                spec = spec.header(CorrelationIdFilter.CORRELATION_HEADER, corrId);
            }
            CompanyProductStatusResponse res = spec.retrieve().body(CompanyProductStatusResponse.class);
            if (res == null || !res.active()) {
                throw new AccessDeniedException("Company does not have an active " + productCode + " subscription.");
            }
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (RestClientException ex) {
            log.warn("subscription-service check failed for productCode={}: {}", productCode, ex.getMessage());
            throw new AccessDeniedException("Unable to verify " + productCode + " subscription.");
        }
    }

    public void requireStudentResourceAccess(String productCode, String resourceId, SubscriptionPackage itemPackage) {
        if (!enforcementEnabled) {
            return;
        }
        String token = resolveCurrentJwtToken();
        if (token == null) {
            throw new AccessDeniedException("Authentication token is required to verify resource access.");
        }
        String pkg = itemPackage != null ? itemPackage.name() : "NONE";
        try {
            var spec = restClient.get()
                    .uri("/api/v1/subscriptions/students/me/products/{code}/items/{itemId}/access?itemPackage={pkg}",
                            productCode, resourceId, pkg)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            String corrId = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (corrId != null) {
                spec = spec.header(CorrelationIdFilter.CORRELATION_HEADER, corrId);
            }
            AccessCheckResponse res = spec.retrieve().body(AccessCheckResponse.class);
            if (res == null || !res.hasAccess()) {
                throw new AccessDeniedException(
                        "Active subscription or item purchase required to access this resource.");
            }
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (RestClientException ex) {
            log.warn("subscription-service access check failed for resourceId={}: {}", resourceId, ex.getMessage());
            throw new AccessDeniedException("Unable to verify resource subscription access.");
        }
    }

    private String resolveCurrentJwtToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            return jwt.getTokenValue();
        }
        return null;
    }

    record CompanyProductStatusResponse(Long companyId, String productCode, boolean active) {}
    record AccessCheckResponse(String userId, Long companyId, String productCode, String itemId, boolean hasAccess) {}
}
