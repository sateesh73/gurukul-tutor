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
 * and company-level user administration permissions.
 */
@Slf4j
@Service("tenantSecurity")
@RequiredArgsConstructor
public class TenantSecurityService {

    public static final Long GURUKUL_COMPANY_ID = 1L;
    public static final String GURUKUL_COMPANY_CODE = "GURUKUL";

    private final UserService userService;

    /**
     * Resolve the current authenticated user's company ID.
     * 1. First inspects UserContext (principal or JWT claims).
     * 2. If missing from claims, resolves by case-insensitive username from database.
     */
    public Long getCurrentCompanyId() {
        if (!UserContext.isAuthenticated()) {
            return null;
        }
        Long fromClaim = UserContext.getCurrentCompanyId();
        if (fromClaim != null) {
            return fromClaim;
        }

        String username = UserContext.getCurrentUsername();
        if (username != null && !username.isBlank()) {
            try {
                UserDto user = userService.findByUsernameIgnoreCase(username);
                return user.companyId();
            } catch (ResourceNotFoundException e) {
                log.debug("Current user '{}' not found in database to resolve companyId", username);
            }
        }
        return null;
    }

    /**
     * Check if the current caller is a Gurukul Admin (superadmin).
     * Gurukul Admins have global cross-tenant privileges across all companies.
     */
    public boolean isGurukulAdmin() {
        if (!UserContext.isAuthenticated()) {
            return false;
        }

        return UserContext.hasRole("GURUKUL_ADMIN")
                || UserContext.hasRole("ROLE_GURUKUL_ADMIN")
                || (UserContext.isAdmin() && GURUKUL_COMPANY_ID.equals(getCurrentCompanyId()));
    }

    /**
     * Check if the user is an admin of the specified company (or Gurukul admin).
     */
    public boolean isCompanyAdmin(Long companyId) {
        if (isGurukulAdmin()) {
            return true;
        }
        if (!UserContext.isAuthenticated() || companyId == null) {
            return false;
        }
        return UserContext.isAdmin() && Objects.equals(getCurrentCompanyId(), companyId);
    }

    /**
     * Check if the caller can list/read users belonging to the specified company.
     * Restricted to Gurukul Admin, or ADMIN / ASSOCIATE of the target company.
     */
    public boolean canReadUsersInCompany(Long companyId) {
        if (isGurukulAdmin()) {
            return true;
        }
        if (!UserContext.isAuthenticated() || companyId == null) {
            return false;
        }
        if (!UserContext.isAdmin() && !UserContext.isAssociate()) {
            return false;
        }
        return Objects.equals(getCurrentCompanyId(), companyId);
    }

    /**
     * Check if user has permission to create users under targetCompanyId.
     */
    public boolean canCreateUserInCompany(Long targetCompanyId) {
        return canCreateUserInCompany(targetCompanyId, null);
    }

    /**
     * Check if user has permission to create users with requestedRole under targetCompanyId.
     * Gurukul admin can create users in any company.
     * Company ADMIN can create users of any role in their own company.
     * Company ASSOCIATE can create non-ADMIN users in their own company.
     */
    public boolean canCreateUserInCompany(Long targetCompanyId, String requestedRole) {
        if (isGurukulAdmin()) {
            return true;
        }
        if (!UserContext.isAuthenticated() || targetCompanyId == null) {
            return false;
        }
        Long userCompanyId = getCurrentCompanyId();
        if (userCompanyId == null || !userCompanyId.equals(targetCompanyId)) {
            return false;
        }
        if (UserContext.isAdmin()) {
            return true;
        }
        if (UserContext.isAssociate()) {
            return !isAdminRole(requestedRole);
        }
        return false;
    }

    /**
     * Check if caller has read access to company metadata for companyId.
     */
    public boolean canAccessCompany(Long companyId) {
        if (isGurukulAdmin()) {
            return true;
        }
        if (!UserContext.isAuthenticated() || companyId == null) {
            return false;
        }
        return Objects.equals(getCurrentCompanyId(), companyId);
    }

    /**
     * Check if caller has read access to a specific target user.
     * Allowed only for GURUKUL_ADMIN, own-company ADMIN/ASSOCIATE, or self.
     */
    public boolean canAccessUser(Long targetUserId) {
        if (!UserContext.isAuthenticated() || targetUserId == null) {
            return false;
        }
        if (isGurukulAdmin()) {
            return true;
        }
        boolean isAdminOrAssociate = UserContext.isAdmin() || UserContext.isAssociate();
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

    /**
     * Check if caller has read access to a specific target user by username.
     * Allowed only for GURUKUL_ADMIN, own-company ADMIN/ASSOCIATE, or self.
     */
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
        if (!UserContext.isAdmin() && !UserContext.isAssociate()) {
            return false;
        }
        try {
            UserDto targetUser = userService.findByUsernameIgnoreCase(targetUsername);
            return Objects.equals(getCurrentCompanyId(), targetUser.companyId());
        } catch (ResourceNotFoundException e) {
            return getCurrentCompanyId() != null;
        }
    }

    /**
     * Check if caller can update or delete targetUserId (and optionally assign requestedRole).
     * Denies ASSOCIATE from managing ADMIN users or promoting any user to ADMIN.
     */
    public boolean canManageUser(Long targetUserId, String requestedRole) {
        if (!UserContext.isAuthenticated() || targetUserId == null) {
            return false;
        }
        if (isGurukulAdmin()) {
            return true;
        }
        boolean isAdmin = UserContext.isAdmin();
        boolean isAssociate = UserContext.isAssociate();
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
        if (normalized.startsWith("ROLE_")) {
            normalized = normalized.substring(5);
        }
        return "ADMIN".equals(normalized) || "GURUKUL_ADMIN".equals(normalized);
    }
}
