package com.gurukul.web;

import com.gurukul.config.CorrelationLoggingFilter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/fallback")
public class FallbackController {

    @RequestMapping("/{service}")
    public ResponseEntity<Map<String, Object>> serviceFallback(
            @PathVariable String service,
            ServerHttpRequest request) {
        String correlationId = request.getHeaders().getFirst(CorrelationLoggingFilter.CORRELATION_HEADER);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "error", "SERVICE_UNAVAILABLE",
                "service", service,
                "correlationId", correlationId != null ? correlationId : "none",
                "message", service + " is temporarily unavailable. Please try again shortly.",
                "timestamp", Instant.now().toString()
        ));
    }
}
