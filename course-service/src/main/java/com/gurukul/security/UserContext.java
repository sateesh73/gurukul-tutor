package com.gurukul.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Public helper to resolve the immutable user ID (JWT subject) from Spring Security Authentication
 * without exposing package-protected security internals.
 */
public final class UserContext {

    private UserContext() {
    }

    public static String extractUserId(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        if (authentication.getCredentials() instanceof Jwt jwt && jwt.getSubject() != null && !jwt.getSubject().isBlank()) {
            return jwt.getSubject();
        }
        if (authentication.getPrincipal() instanceof Jwt jwt && jwt.getSubject() != null && !jwt.getSubject().isBlank()) {
            return jwt.getSubject();
        }
        return authentication.getName();
    }
}
