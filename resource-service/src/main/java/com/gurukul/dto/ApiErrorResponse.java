package com.gurukul.dto;

import java.time.Instant;
import java.util.Map;

public record ApiErrorResponse(
        String error,
        String message,
        int status,
        String path,
        String correlationId,
        Instant timestamp,
        Map<String, String> fieldErrors
) {
}
