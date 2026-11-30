package com.gurukul.client;

import com.gurukul.exception.ResourceNotFoundException;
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

    @Autowired
    public CourseClient(
            @Value("${app.course.base-url:http://localhost:8041}") String baseUrl,
            @Value("${app.course.validation-enabled:true}") boolean validationEnabled) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
        this.validationEnabled = validationEnabled;
    }

    CourseClient(RestClient.Builder restClientBuilder, String baseUrl, boolean validationEnabled) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.validationEnabled = validationEnabled;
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
        try {
            CourseSummary summary = restClient.get()
                    .uri("/api/v1/courses/{courseId}", courseId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(CourseSummary.class);
            if (summary == null) {
                throw new ResourceNotFoundException("Course not found: " + courseId);
            }
            return summary;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Referenced course not found: " + courseId);
        } catch (HttpClientErrorException.Forbidden ex) {
            throw new AccessDeniedException("Access denied to referenced course: " + courseId);
        } catch (RestClientException ex) {
            log.warn("course-service validation call failed for courseId={}: {}", courseId, ex.getMessage());
            throw new IllegalStateException("Unable to validate referenced course: " + courseId, ex);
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

    public record CourseSummary(
            String courseId,
            Long companyId,
            String status,
            BigDecimal price,
            String subscriptionPackage
    ) {
    }
}
