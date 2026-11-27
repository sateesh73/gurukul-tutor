package com.gurukul.security;

import java.time.LocalDateTime;

/**
 * Standard error response payload for security handlers.
 * Package-protected within the security feature package.
 */
record ApiErrorResponse(
        int status,
        String error,
        String message,
        LocalDateTime timestamp
) {
    ApiErrorResponse(int status, String error, String message) {
        this(status, error, message, LocalDateTime.now());
    }
}
