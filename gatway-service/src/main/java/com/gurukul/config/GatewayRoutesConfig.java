package com.gurukul.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayRoutesConfig {

    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("auth-service", r -> r
                        .path("/api/v1/auth/**", "/api/v1/companies/**", "/api/v1/users/**", "/api/v1/audit-logs/**")
                        .filters(f -> f.circuitBreaker(c -> c
                                .setName("authServiceCB")
                                .setFallbackUri("forward:/fallback/auth-service")))
                        .uri("lb://auth-service"))
                .route("course-service", r -> r
                        .path("/api/v1/courses/**", "/api/v1/progress/**", "/media/**")
                        .filters(f -> f.circuitBreaker(c -> c
                                .setName("courseServiceCB")
                                .setFallbackUri("forward:/fallback/course-service")))
                        .uri("lb://course-service"))
                .route("subscription-service", r -> r
                        .path("/api/v1/products/**", "/api/v1/subscriptions/**")
                        .filters(f -> f.circuitBreaker(c -> c
                                .setName("subscriptionServiceCB")
                                .setFallbackUri("forward:/fallback/subscription-service")))
                        .uri("lb://subscription-service"))
                .route("quiz-service", r -> r
                        .path("/api/v1/quizzes/**")
                        .filters(f -> f.circuitBreaker(c -> c
                                .setName("quizServiceCB")
                                .setFallbackUri("forward:/fallback/quiz-service")))
                        .uri("lb://quiz-service"))
                .route("resource-service", r -> r
                        .path("/api/v1/resources/**", "/api/v1/notes/**", "/api/v1/attendance/**", "/api/v1/chat/**", "/api/v1/search/**", "/api/v1/studio/**", "/api/v1/sandbox/**", "/api/v1/notifications/**")
                        .filters(f -> f.circuitBreaker(c -> c
                                .setName("resourceServiceCB")
                                .setFallbackUri("forward:/fallback/resource-service")))
                        .uri("lb://resource-service"))
                .build();
    }
}
