package com.gurukul.authservice.security;

import com.gurukul.authservice.dto.UserDto;
import com.gurukul.authservice.exception.ResourceNotFoundException;
import com.gurukul.authservice.user.Access;
import com.gurukul.authservice.user.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * Multi-tenant authorization and security service.
 * Handles company boundary isolation, Gurukul Admin superadmin rules,
 * context-switched support access, and top-to-bottom company-level RBAC.
 */
@Slf4j
@Service("tenantSecurity")
@RequiredArgsConstructor
public class TenantSecurityService {

    public static final Long GURUKUL_COMPANY_ID = ContextSwitchService.GURUKUL_COMPANY_ID;
    public static final String GURUKUL_COMPANY_CODE = "GURUKUL";

    private final UserService userService;
    private final ContextSwitchService contextSwitchService;

    public Long getCurrentCompanyId() {
        return contextSwitchService.resolveEffectiveCompanyId();
    }

    public boolean isContextSwitched() {
        return contextSwitchService.isContextSwitched();
    }

    /**
     * Effective Gurukul Admin check: true when caller is a home Gurukul Admin AND has not downgraded
     * their effective access level below ADMIN via X-Access-Context.
     */
    public boolean isGurukulAdmin() {
        return contextSwitchService.isHomeGurukulAdmin()
                && contextSwitchService.resolveEffectiveAccess() == Access.ADMIN;
    }

    public boolean isGurukulAssociate() {
        return contextSwitchService.isHomeGurukulAssociate()
                || (contextSwitchService.isHomeGurukulAdmin()
                && contextSwitchService.resolveEffectiveAccess() == Access.ASSOCIATE);
    }

    public boolean isCompanyAdmin(Long companyId) {
        if (isGurukulAdmin()) {
            return true;
        }
        if (!UserContext.isAuthenticated() || companyId == null) {
            return false;
        }
        return effectiveAccess() == Access.ADMIN && Objects.equals(getCurrentCompanyId(), companyId);
    }

    public boolean canReadAuditLogs() {
        return isGurukulAdmin() || effectiveAccess() == Access.ADMIN;
    }

    public boolean canReadUsersInCompany(Long companyId) {
        if (isGurukulAdmin()) {
            return true;
        }
        if (!UserContext.isAuthenticated() || companyId == null) {
            return false;
        }
        Access access = effectiveAccess();
        if (access != Access.ADMIN && access != Access.ASSOCIATE) {
            return false;
        }
        return Objects.equals(getCurrentCompanyId(), companyId);
    }

    public boolean canCreateUserInCompany(Long targetCompanyId) {
        return canCreateUserInCompany(targetCompanyId, null);
    }

    public boolean canCreateUserInCompany(Long targetCompanyId, String requestedRole) {
        if (isGurukulAdmin()) {
            return true;
        }
        if (!UserContext.isAuthenticated() || targetCompanyId == null) {
            return false;
        }
        Long effectiveCompanyId = getCurrentCompanyId();
        if (effectiveCompanyId == null || !effectiveCompanyId.equals(targetCompanyId)) {
            return false;
        }
        Access access = effectiveAccess();
        if (access == Access.ADMIN) {
            return true;
        }
        if (access == Access.ASSOCIATE) {
            return !isAdminRole(requestedRole);
        }
        return false;
    }

    public boolean canAccessCompany(Long companyId) {
        if (isGurukulAdmin()) {
            return true;
        }
        if (!UserContext.isAuthenticated() || companyId == null) {
            return false;
        }
        return Objects.equals(getCurrentCompanyId(), companyId);
    }

    public boolean canAccessUser(Long targetUserId) {
        if (!UserContext.isAuthenticated() || targetUserId == null) {
            return false;
        }
        if (isGurukulAdmin()) {
            return true;
        }
        Access access = effectiveAccess();
        boolean isAdminOrAssociate = access == Access.ADMIN || access == Access.ASSOCIATE;
        try {
            UserDto targetUser = userService.findById(targetUserId);
            if (isSelf(targetUser)) {
                return true;
            }
            if (!isAdminOrAssociate) {
                return false;
            }
            return Objects.equals(getCurrentCompanyId(), targetUser.companyId());
        } catch (ResourceNotFoundException e) {
            return isAdminOrAssociate && getCurrentCompanyId() != null;
        }
    }

    public boolean canAccessUsername(String targetUsername) {
        if (!UserContext.isAuthenticated() || targetUsername == null || targetUsername.isBlank()) {
            return false;
        }
        if (isGurukulAdmin()) {
            return true;
        }
        String currentUsername = UserContext.getCurrentUsername();
        if (currentUsername != null && currentUsername.equalsIgnoreCase(targetUsername)) {
            return true;
        }
        Access access = effectiveAccess();
        if (access != Access.ADMIN && access != Access.ASSOCIATE) {
            return false;
        }
        try {
            UserDto targetUser = userService.findByUsernameIgnoreCase(targetUsername);
            return Objects.equals(getCurrentCompanyId(), targetUser.companyId());
        } catch (ResourceNotFoundException e) {
            return getCurrentCompanyId() != null;
        }
    }

    public boolean canManageUser(Long targetUserId, String requestedRole) {
        if (!UserContext.isAuthenticated() || targetUserId == null) {
            return false;
        }
        if (isGurukulAdmin()) {
            return true;
        }
        Access access = effectiveAccess();
        boolean isAdmin = access == Access.ADMIN;
        boolean isAssociate = access == Access.ASSOCIATE;
        if (!isAdmin && !isAssociate) {
            return false;
        }
        Long callerCompanyId = getCurrentCompanyId();
        if (callerCompanyId == null) {
            return false;
        }
        if (!isAdmin && isAdminRole(requestedRole)) {
            return false;
        }
        try {
            UserDto targetUser = userService.findById(targetUserId);
            if (!Objects.equals(callerCompanyId, targetUser.companyId())) {
                return false;
            }
            if (!isAdmin && targetUser.access() == Access.ADMIN) {
                return false;
            }
            return true;
        } catch (ResourceNotFoundException e) {
            return true;
        }
    }

    private Access effectiveAccess() {
        return contextSwitchService.resolveEffectiveAccess();
    }

    private boolean isSelf(UserDto targetUser) {
        Long currentUserId = UserContext.getCurrentUserId();
        if (currentUserId != null && currentUserId.equals(targetUser.userId())) {
            return true;
        }
        String currentUsername = UserContext.getCurrentUsername();
        if (currentUsername != null && currentUsername.equalsIgnoreCase(targetUser.username())) {
            return true;
        }
        String currentEmail = UserContext.getEmail();
        return currentEmail != null && currentEmail.equalsIgnoreCase(targetUser.email());
    }

    private boolean isAdminRole(String requestedRole) {
        if (requestedRole == null || requestedRole.isBlank()) {
            return false;
        }
        String normalized = requestedRole.trim().toUpperCase();
        return "ADMIN".equals(normalized) || "GURUKUL_ADMIN".equals(normalized) || "ROLE_ADMIN".equals(normalized);
    }
}
