package com.gurukul.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Public helper to resolve the immutable user ID (JWT subject) and company ID
 * from Spring Security Authentication without exposing package-protected security internals.
 */
public final class UserContext {

    private UserContext() {
    }

    public static String extractUserId(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        Jwt jwt = extractJwt(authentication);
        if (jwt != null && jwt.getSubject() != null && !jwt.getSubject().isBlank()) {
            return jwt.getSubject();
        }
        return authentication.getName();
    }

    public static String extractUsername(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        Jwt jwt = extractJwt(authentication);
        if (jwt != null) {
            String preferred = jwt.getClaimAsString("preferred_username");
            if (preferred != null && !preferred.isBlank()) {
                return preferred;
            }
        }
        return authentication.getName();
    }

    public static Long extractCompanyId(Authentication authentication) {
        Jwt jwt = extractJwt(authentication);
        if (jwt == null) {
            return null;
        }
        Object claim = jwt.getClaim("company_id");
        if (claim == null) {
            claim = jwt.getClaim("companyId");
        }
        if (claim instanceof Number num) {
            return num.longValue();
        }
        if (claim instanceof String str && !str.isBlank()) {
            try {
                return Long.parseLong(str.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static Long requireCompanyId(Authentication authentication) {
        Long companyId = extractCompanyId(authentication);
        if (companyId == null) {
            throw new AccessDeniedException("Access denied: company_id claim is required.");
        }
        return companyId;
    }

    public static boolean hasStaffRole(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .anyMatch(auth -> "ROLE_GURUKUL_ADMIN".equals(auth)
                        || "ROLE_ADMIN".equals(auth)
                        || "ROLE_ASSOCIATE".equals(auth)
                        || "ROLE_TEACHER".equals(auth));
    }

    public static boolean isAdminOrAssociate(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .anyMatch(auth -> "ROLE_GURUKUL_ADMIN".equals(auth)
                        || "ROLE_ADMIN".equals(auth)
                        || "ROLE_ASSOCIATE".equals(auth));
    }

    private static Jwt extractJwt(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        if (authentication.getCredentials() instanceof Jwt jwt) {
            return jwt;
        }
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            return jwt;
        }
        return null;
    }
}
