package com.gurukul.web;

import com.gurukul.config.CorrelationLoggingFilter;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;

import static org.junit.jupiter.api.Assertions.*;

class FallbackControllerTest {

    @Test
    void returns503WithServiceAndCorrelationIdWhenDownstreamUnavailable() {
        FallbackController controller = new FallbackController();
        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/courses")
                .header(CorrelationLoggingFilter.CORRELATION_HEADER, "cb-test-123")
                .build();

        var response = controller.serviceFallback("course-service", request);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("SERVICE_UNAVAILABLE", response.getBody().get("error"));
        assertEquals("course-service", response.getBody().get("service"));
        assertEquals("cb-test-123", response.getBody().get("correlationId"));
    }
}
