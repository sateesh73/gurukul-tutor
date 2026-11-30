package com.gurukul.client;

import com.gurukul.exception.BadRequestException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CourseClientTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void setJwtInContext(String tokenValue) {
        Jwt jwt = Jwt.withTokenValue(tokenValue)
                .header("alg", "RS256")
                .subject("teacher-1")
                .claim("company_id", 2L)
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(jwt, jwt));
    }

    @Test
    void validateCourseExistsAndGetCourseSummaryShouldWorkOn200AndThrowOn404() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        CourseClient client = new CourseClient(builder, "http://course-service:8041", true);

        setJwtInContext("teacher-jwt-999");
        server.expect(requestTo("http://course-service:8041/api/v1/courses/course-1"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer teacher-jwt-999"))
                .andRespond(withSuccess(
                        "{\"courseId\":\"course-1\",\"companyId\":2,\"status\":\"PUBLISHED\",\"price\":29.00,\"subscriptionPackage\":\"GOLD\"}",
                        MediaType.APPLICATION_JSON));

        CourseClient.CourseSummary summary = client.getCourseSummary("course-1");
        assertThat(summary).isNotNull();
        assertThat(summary.subscriptionPackage()).isEqualTo("GOLD");
        server.verify();

        server.reset();
        server.expect(requestTo("http://course-service:8041/api/v1/courses/missing"))
                .andRespond(withResourceNotFound());

        assertThatThrownBy(() -> client.validateCourseExists("missing"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Referenced course not found");
    }

    @Test
    void shouldFailClosedWhenValidationEnabledAndJwtMissing() {
        RestClient.Builder builder = RestClient.builder();
        CourseClient client = new CourseClient(builder, "http://course-service:8041", true);
        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> client.validateCourseExists("course-1"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> client.getCourseSummary("course-1"))
                .isInstanceOf(AccessDeniedException.class);
    }
}
