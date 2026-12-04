package com.gurukul.authservice.security;

import com.gurukul.authservice.audit.AuditLogService;
import com.gurukul.authservice.company.CompanyService;
import com.gurukul.authservice.dto.CompanyDto;
import com.gurukul.authservice.dto.ContextSwitchResponse;
import com.gurukul.authservice.dto.UserDto;
import com.gurukul.authservice.exception.ResourceNotFoundException;
import com.gurukul.authservice.user.Access;
import com.gurukul.authservice.user.UserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Objects;

/**
 * Service managing cross-company and access-level context switching for Gurukul Admin and Gurukul Associate users.
 * Reads {@code X-Company-Context} and {@code X-Access-Context} headers and enforces top-to-bottom privilege bounds.
 */
@Slf4j
@Service("contextSwitchService")
@RequiredArgsConstructor
public class ContextSwitchService {

    public static final String CONTEXT_HEADER = "X-Company-Context";
    public static final String ACCESS_HEADER = "X-Access-Context";
    public static final Long GURUKUL_COMPANY_ID = 1L;

    private final CompanyService companyService;
    private final UserService userService;
    private final AuditLogService auditLogService;

    public Long getHomeCompanyId() {
        if (!UserContext.isAuthenticated()) {
            return null;
        }
        Long fromClaim = UserContext.getCurrentCompanyId();
        if (fromClaim != null) {
            return fromClaim;
        }
        String username = UserContext.getCurrentUsername();
        if (StringUtils.hasText(username)) {
            try {
                UserDto user = userService.findByUsernameIgnoreCase(username);
                return user.companyId();
            } catch (ResourceNotFoundException e) {
                log.debug("User '{}' not found in DB while resolving home companyId", username);
            }
        }
        return null;
    }

    public boolean isHomeGurukulAdmin() {
        if (!UserContext.isAuthenticated()) {
            return false;
        }
        return UserContext.hasRole("GURUKUL_ADMIN")
                || UserContext.hasRole("ROLE_GURUKUL_ADMIN")
                || (UserContext.isAdmin() && GURUKUL_COMPANY_ID.equals(getHomeCompanyId()));
    }

    public boolean isHomeGurukulAssociate() {
        if (!UserContext.isAuthenticated() || isHomeGurukulAdmin()) {
            return false;
        }
        return UserContext.isAssociate() && GURUKUL_COMPANY_ID.equals(getHomeCompanyId());
    }

    public boolean canSwitchContext() {
        return isHomeGurukulAdmin() || isHomeGurukulAssociate();
    }

    public Long resolveEffectiveCompanyId() {
        Long homeCompanyId = getHomeCompanyId();
        Long requested = extractRequestedContextCompanyId();
        if (requested == null || Objects.equals(requested, homeCompanyId)) {
            return homeCompanyId;
        }
        if (!canSwitchContext()) {
            throw new AccessDeniedException(
                    "Access denied: Only Gurukul Admin or Gurukul Associate can switch company context.");
        }
        companyService.findById(requested);
        return requested;
    }

    /**
     * Resolve effective Access level, honoring {@code X-Access-Context} when caller canSwitchContext()
     * and requested level is equal to or lower than their home privilege (top-to-bottom).
     */
    public Access resolveEffectiveAccess() {
        Access homeAccess = resolveHomeAccess();
        Access requested = extractRequestedAccess();
        if (requested == null || requested == homeAccess) {
            return homeAccess;
        }
        if (!canSwitchContext()) {
            throw new AccessDeniedException(
                    "Access denied: Only Gurukul Admin or Gurukul Associate can switch access level.");
        }
        if (requested.getLevel() < homeAccess.getLevel()) {
            throw new AccessDeniedException(
                    "Access denied: Cannot escalate above your own access level (" + homeAccess + ").");
        }
        return requested;
    }

    public boolean isContextSwitched() {
        if (!canSwitchContext()) {
            return false;
        }
        Long home = getHomeCompanyId();
        Long effective = resolveEffectiveCompanyId();
        Access homeAccess = resolveHomeAccess();
        Access effectiveAccess = resolveEffectiveAccess();
        return (effective != null && !Objects.equals(effective, home)) || effectiveAccess != homeAccess;
    }

    public ContextSwitchResponse switchContext(Long targetCompanyId) {
        return switchContext(targetCompanyId, null);
    }

    public ContextSwitchResponse switchContext(Long targetCompanyId, Access requestedAccess) {
        if (!canSwitchContext()) {
            throw new AccessDeniedException(
                    "Access denied: Only Gurukul Admin or Gurukul Associate can switch company context.");
        }
        CompanyDto company = companyService.findById(targetCompanyId);
        Long homeCompanyId = getHomeCompanyId();
        Access homeAccess = resolveHomeAccess();
        Access effectiveAccess = requestedAccess != null ? requestedAccess : homeAccess;
        if (effectiveAccess.getLevel() < homeAccess.getLevel()) {
            throw new AccessDeniedException(
                    "Access denied: Cannot escalate above your own access level (" + homeAccess + ").");
        }
        boolean switched = !Objects.equals(homeCompanyId, company.companyId()) || effectiveAccess != homeAccess;

        log.info("Context switch by user='{}' (homeCompany={}, effectiveAccess={}) -> targetCompany={} ({})",
                UserContext.getCurrentUsername(), homeCompanyId, effectiveAccess,
                company.companyId(), company.code());
        auditLogService.record(
                "CONTEXT_SWITCH",
                company.companyId(),
                company.code(),
                "Switched context to companyId=" + company.companyId() + " with access=" + effectiveAccess
        );

        return new ContextSwitchResponse(
                homeCompanyId,
                company.companyId(),
                company.name(),
                company.code(),
                effectiveAccess,
                switched
        );
    }

    public ContextSwitchResponse getCurrentContext() {
        Long effectiveCompanyId = resolveEffectiveCompanyId();
        if (effectiveCompanyId == null) {
            throw new AccessDeniedException("Access denied: Authenticated user has no company context.");
        }
        CompanyDto company = companyService.findById(effectiveCompanyId);
        Long homeCompanyId = getHomeCompanyId();
        Access effectiveAccess = resolveEffectiveAccess();
        boolean switched = canSwitchContext()
                && (!Objects.equals(homeCompanyId, company.companyId()) || effectiveAccess != resolveHomeAccess());
        return new ContextSwitchResponse(
                homeCompanyId,
                company.companyId(),
                company.name(),
                company.code(),
                effectiveAccess,
                switched
        );
    }

    private Access resolveHomeAccess() {
        if (isHomeGurukulAdmin() || UserContext.isAdmin()) return Access.ADMIN;
        if (UserContext.isAssociate()) return Access.ASSOCIATE;
        if (UserContext.isTeacher()) return Access.TEACHER;
        if (UserContext.isStudent()) return Access.STUDENT;
        return Access.TEMP;
    }

    private Long extractRequestedContextCompanyId() {
        HttpServletRequest request = currentRequest();
        if (request == null) return null;
        String raw = request.getHeader(CONTEXT_HEADER);
        if (!StringUtils.hasText(raw)) return null;
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid " + CONTEXT_HEADER + " header value: " + raw);
        }
    }

    private Access extractRequestedAccess() {
        HttpServletRequest request = currentRequest();
        if (request == null) return null;
        String raw = request.getHeader(ACCESS_HEADER);
        if (!StringUtils.hasText(raw)) return null;
        try {
            return Access.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid " + ACCESS_HEADER + " header value: " + raw);
        }
    }

    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }
}
