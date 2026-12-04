package com.gurukul.authservice.web;

import com.gurukul.authservice.audit.AuditLogService;
import com.gurukul.authservice.dto.AuditLogDto;
import com.gurukul.authservice.security.ContextSwitchService;
import com.gurukul.authservice.security.TenantSecurityService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogService auditLogService;
    private final TenantSecurityService tenantSecurityService;
    private final ContextSwitchService contextSwitchService;

    @GetMapping
    public List<AuditLogDto> getAuditLogs(@RequestParam(defaultValue = "50") int limit) {
        if (!tenantSecurityService.canReadAuditLogs()) {
            throw new AccessDeniedException("Access denied: Only Gurukul Admin or Company Admin can view audit logs.");
        }
        if (tenantSecurityService.isGurukulAdmin() && !contextSwitchService.isContextSwitched()) {
            return auditLogService.findRecent(null, limit);
        }
        Long effectiveCompanyId = contextSwitchService.resolveEffectiveCompanyId();
        return auditLogService.findRecent(effectiveCompanyId, limit);
    }
}
