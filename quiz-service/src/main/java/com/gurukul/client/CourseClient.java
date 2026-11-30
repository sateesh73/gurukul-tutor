package com.gurukul.client;

import com.gurukul.exception.BadRequestException;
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
 * Synchronous REST client for validating referenced courses and querying course metadata from course-service.
 * Fails closed when validation is enabled and caller JWT is missing.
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

    public void validateCourseExists(String courseId) {
        if (!validationEnabled || !StringUtils.hasText(courseId)) {
            return;
        }
        getCourseSummary(courseId);
    }

    public CourseSummary getCourseSummary(String courseId) {
        if (!validationEnabled || !StringUtils.hasText(courseId)) {
            return null;
        }
        String token = resolveCurrentJwtToken();
        if (token == null) {
            throw new AccessDeniedException("Authentication token is required to validate referenced course.");
        }
        try {
            CourseSummary summary = restClient.get()
                    .uri("/api/v1/courses/{courseId}", courseId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(CourseSummary.class);
            if (summary == null) {
                throw new BadRequestException("Referenced course not found: " + courseId);
            }
            return summary;
        } catch (HttpClientErrorException.NotFound | HttpClientErrorException.Forbidden ex) {
            throw new BadRequestException("Referenced course not found or not accessible: " + courseId);
        } catch (RestClientException ex) {
            log.warn("course-service validation call failed: {}", ex.getMessage());
            throw new BadRequestException("Unable to validate referenced course: " + courseId);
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
