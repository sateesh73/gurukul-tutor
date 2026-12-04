package com.gurukul.web;

import com.gurukul.config.CorrelationLoggingFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(FallbackController.class);

    @RequestMapping("/{service}")
    public ResponseEntity<Map<String, Object>> serviceFallback(
            @PathVariable String service,
            ServerHttpRequest request) {
        String correlationId = request.getHeaders().getFirst(CorrelationLoggingFilter.CORRELATION_HEADER);
        String corrId = correlationId != null ? correlationId : "none";
        String method = request.getMethod().name();
        String path = request.getURI().getPath();

        log.error("[corrId={}] CIRCUIT_BREAKER_FALLBACK service={} method={} path={} status=503",
                corrId, service, method, path);

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "error", "SERVICE_UNAVAILABLE",
                "service", service,
                "correlationId", corrId,
                "message", service + " is temporarily unavailable. Please try again shortly.",
                "timestamp", Instant.now().toString()
        ));
    }
}
