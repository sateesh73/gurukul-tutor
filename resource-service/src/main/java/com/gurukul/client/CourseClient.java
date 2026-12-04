package com.gurukul.client;

import com.gurukul.security.CorrelationIdFilter;
import com.gurukul.util.CorrelationUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Component
public class CourseClient {

    private final RestClient restClient;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Autowired
    public CourseClient(
            @Value("${app.course.base-url:http://localhost:8041}") String baseUrl,
            @Autowired(required = false) CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    public Optional<String> resolveCourseTitle(String courseId, String fallbackTitle) {
        if (!StringUtils.hasText(courseId)) {
            return Optional.ofNullable(fallbackTitle);
        }
        String token = resolveJwt();
        if (token == null) {
            return Optional.ofNullable(fallbackTitle);
        }
        String corrId = CorrelationUtils.currentOrNone();
        java.util.function.Supplier<Optional<String>> call = () -> {
            @SuppressWarnings("unchecked")
            Map<String, Object> resp = restClient.get()
                    .uri("/api/v1/courses/{courseId}", courseId.trim())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .header(CorrelationIdFilter.CORRELATION_HEADER, corrId)
                    .retrieve()
                    .body(Map.class);
            if (resp != null && resp.get("name") instanceof String name && StringUtils.hasText(name)) {
                return Optional.of(name.trim());
            }
            return Optional.ofNullable(fallbackTitle);
        };

        if (circuitBreakerFactory == null) {
            try {
                return call.get();
            } catch (Exception ex) {
                log.warn("[corrId={}] COURSE_SERVICE_UNAVAILABLE courseId={} reason={}", corrId, courseId, ex.getMessage());
                return Optional.ofNullable(fallbackTitle);
            }
        }
        return circuitBreakerFactory.create("course-service").run(
                call::get,
                throwable -> {
                    log.warn("[corrId={}] COURSE_SERVICE_FALLBACK courseId={} reason={}", corrId, courseId, throwable.getMessage());
                    return Optional.ofNullable(fallbackTitle);
                }
        );
    }

    private String resolveJwt() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            return jwt.getTokenValue();
        }
        if (auth != null && auth.getCredentials() instanceof Jwt jwt) {
            return jwt.getTokenValue();
        }
        return null;
    }
}
