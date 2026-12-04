package com.gurukul.client;

import com.gurukul.exception.ResourceNotFoundException;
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
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Synchronous REST client for querying course metadata (publication status & authoritative price)
 * from course-service during student item purchases. Fails closed when JWT is missing.
 */
@Slf4j
@Component
public class CourseClient {

    private final RestClient restClient;
    private final boolean validationEnabled;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Autowired
    public CourseClient(
            @Value("${app.course.base-url:http://localhost:8041}") String baseUrl,
            @Value("${app.course.validation-enabled:true}") boolean validationEnabled,
            @Autowired(required = false) CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
        this.validationEnabled = validationEnabled;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    CourseClient(RestClient.Builder restClientBuilder, String baseUrl, boolean validationEnabled) {
        this(restClientBuilder, baseUrl, validationEnabled, null);
    }

    CourseClient(RestClient.Builder restClientBuilder, String baseUrl, boolean validationEnabled,
                 CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.validationEnabled = validationEnabled;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    public CourseSummary getCourseSummary(String courseId) {
        if (!validationEnabled) {
            return null;
        }
        if (!StringUtils.hasText(courseId)) {
            throw new IllegalArgumentException("Course ID must not be blank.");
        }
        String token = resolveCurrentJwtToken();
        if (token == null) {
            throw new AccessDeniedException("Authentication token is required to validate course purchase.");
        }
        String corrId = MDC.get(CorrelationIdFilter.MDC_KEY);
        java.util.function.Supplier<CourseSummary> call = () -> {
            try {
                var spec = restClient.get()
                        .uri("/api/v1/courses/{courseId}", courseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
                if (corrId != null) {
                    spec = spec.header(CorrelationIdFilter.CORRELATION_HEADER, corrId);
                }
                CourseSummary summary = spec.retrieve().body(CourseSummary.class);
                if (summary == null) {
                    throw new ResourceNotFoundException("Course not found: " + courseId);
                }
                return summary;
            } catch (HttpClientErrorException.NotFound ex) {
                throw new ResourceNotFoundException("Referenced course not found: " + courseId);
            } catch (HttpClientErrorException.Forbidden ex) {
                throw new AccessDeniedException("Access denied to referenced course: " + courseId);
            }
        };

        if (circuitBreakerFactory == null) {
            try {
                return call.get();
            } catch (RestClientException ex) {
                log.error("[corrId={}] DOWNSTREAM_UNAVAILABLE targetService=course-service courseId={} reason={}",
                        corrId != null ? corrId : "none", courseId, ex.getMessage());
                throw new IllegalStateException("Unable to validate referenced course: " + courseId, ex);
            }
        }
        return circuitBreakerFactory.create("course-service").run(
                call::get,
                throwable -> {
                    if (throwable instanceof ResourceNotFoundException rnfe) {
                        throw rnfe;
                    }
                    if (throwable instanceof AccessDeniedException ade) {
                        throw ade;
                    }
                    log.error("[corrId={}] DOWNSTREAM_CIRCUIT_FALLBACK targetService=course-service courseId={} reason={}",
                            corrId != null ? corrId : "none", courseId, throwable.getMessage());
                    throw new IllegalStateException("Unable to validate referenced course: " + courseId, throwable);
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

    public record CourseSummary(
            String courseId,
            Long companyId,
            String status,
            BigDecimal price,
            String subscriptionPackage
    ) {
    }
}
