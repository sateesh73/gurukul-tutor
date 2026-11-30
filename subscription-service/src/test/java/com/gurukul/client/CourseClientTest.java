package com.gurukul.client;

import com.gurukul.exception.ResourceNotFoundException;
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
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class CourseClientTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void setJwtInContext(String tokenValue) {
        Jwt jwt = Jwt.withTokenValue(tokenValue)
                .header("alg", "RS256")
                .subject("stu-1")
                .claim("company_id", 2L)
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(jwt, jwt));
    }

    @Test
    void getCourseSummaryShouldReturnSummaryWhenPublishedAndThrowOnNotFoundOrForbidden() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        CourseClient client = new CourseClient(builder, "http://course-service:8041", true);

        setJwtInContext("jwt-123");
        server.expect(requestTo("http://course-service:8041/api/v1/courses/c-101"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer jwt-123"))
                .andRespond(withSuccess(
                        "{\"courseId\":\"c-101\",\"companyId\":2,\"status\":\"PUBLISHED\",\"price\":49.99,\"subscriptionPackage\":\"NONE\"}",
                        MediaType.APPLICATION_JSON));

        CourseClient.CourseSummary summary = client.getCourseSummary("c-101");
        assertThat(summary).isNotNull();
        assertThat(summary.status()).isEqualTo("PUBLISHED");
        assertThat(summary.price()).isEqualByComparingTo("49.99");
        server.verify();

        server.reset();
        server.expect(requestTo("http://course-service:8041/api/v1/courses/c-missing"))
                .andRespond(withResourceNotFound());

        assertThatThrownBy(() -> client.getCourseSummary("c-missing"))
                .isInstanceOf(ResourceNotFoundException.class);

        server.reset();
        server.expect(requestTo("http://course-service:8041/api/v1/courses/c-denied"))
                .andRespond(withForbiddenRequest());

        assertThatThrownBy(() -> client.getCourseSummary("c-denied"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void shouldFailClosedWhenValidationEnabledAndJwtMissing() {
        RestClient.Builder builder = RestClient.builder();
        CourseClient client = new CourseClient(builder, "http://course-service:8041", true);
        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> client.getCourseSummary("c-101"))
                .isInstanceOf(AccessDeniedException.class);

        CourseClient disabledClient = new CourseClient(builder, "http://course-service:8041", false);
        assertThat(disabledClient.getCourseSummary("c-101")).isNull();
    }
}
