package com.gurukul.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;

/**
 * Shared JWT & header context extraction helpers for all REST controllers.
 */
public final class RequestContext {

    private RequestContext() {
    }

    public static String resolveUserId(Jwt jwt) {
        if (jwt != null) {
            if (StringUtils.hasText(jwt.getSubject())) {
                return jwt.getSubject().trim();
            }
            String userId = jwt.getClaimAsString("user_id");
            if (StringUtils.hasText(userId)) {
                return userId.trim();
            }
            String username = jwt.getClaimAsString("preferred_username");
            if (StringUtils.hasText(username)) {
                return username.trim();
            }
        }
        return "anonymous";
    }

    public static String resolveUsername(Jwt jwt) {
        if (jwt != null && StringUtils.hasText(jwt.getClaimAsString("preferred_username"))) {
            return jwt.getClaimAsString("preferred_username").trim();
        }
        return resolveUserId(jwt);
    }

    public static String resolveEmail(Jwt jwt) {
        return jwt != null ? jwt.getClaimAsString("email") : null;
    }

    public static Long resolveCompanyId(Jwt jwt, String companyContext) {
        if (StringUtils.hasText(companyContext)) {
            return Long.parseLong(companyContext.trim());
        }
        if (jwt != null) {
            Object claim = jwt.getClaim("company_id");
            if (claim instanceof Number n) {
                return n.longValue();
            }
            if (claim instanceof String s && StringUtils.hasText(s)) {
                return Long.parseLong(s.trim());
            }
        }
        return 1L;
    }

    public static boolean isStaff(Authentication auth, String accessContext) {
        if (StringUtils.hasText(accessContext)) {
            String upper = accessContext.trim().toUpperCase();
            return "ADMIN".equals(upper)
                    || "ASSOCIATE".equals(upper)
                    || "TEACHER".equals(upper)
                    || "GURUKUL_ADMIN".equals(upper);
        }
        if (auth == null) {
            return false;
        }
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", "").toUpperCase())
                .anyMatch(r -> r.equals("GURUKUL_ADMIN")
                        || r.equals("ADMIN")
                        || r.equals("ASSOCIATE")
                        || r.equals("TEACHER"));
    }

    public static void requireStaff(Authentication auth, String accessContext, String message) {
        if (!isStaff(auth, accessContext)) {
            throw new AccessDeniedException(message);
        }
    }

    public static String resolveRole(Authentication auth, String accessContext) {
        if (StringUtils.hasText(accessContext)) {
            return accessContext.trim().toUpperCase();
        }
        if (auth != null && !auth.getAuthorities().isEmpty()) {
            return auth.getAuthorities().iterator().next().getAuthority().replace("ROLE_", "").toUpperCase();
        }
        return "STUDENT";
    }
}
