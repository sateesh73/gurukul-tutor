package com.gurukul.authservice.audit;

import com.gurukul.authservice.dto.AuditLogDto;
import com.gurukul.authservice.security.CorrelationIdFilter;
import com.gurukul.authservice.security.UserContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    @Transactional
    public void record(String action, Long companyId, String target, String details) {
        String actor = UserContext.isAuthenticated() && UserContext.getCurrentUsername() != null
                ? UserContext.getCurrentUsername()
                : "system";
        String corrId = MDC.get(CorrelationIdFilter.MDC_KEY);
        AuditLog entry = AuditLog.builder()
                .action(action)
                .actorUsername(actor)
                .companyId(companyId)
                .target(target)
                .details(details)
                .correlationId(corrId != null ? corrId : "none")
                .build();
        auditLogRepository.save(entry);
        log.info("[AUDIT] action={} actor={} companyId={} target={} details={}",
                action, actor, companyId, target, details);
    }

    @Transactional(readOnly = true)
    public List<AuditLogDto> findRecent(Long companyId, int limit) {
        int capped = Math.max(1, Math.min(limit, 200));
        var pageable = PageRequest.of(0, capped);
        var page = companyId != null
                ? auditLogRepository.findByCompanyIdOrderByCreatedAtDesc(companyId, pageable)
                : auditLogRepository.findAllByOrderByCreatedAtDesc(pageable);
        return page.getContent().stream()
                .map(a -> new AuditLogDto(
                        a.getId(),
                        a.getAction(),
                        a.getActorUsername(),
                        a.getCompanyId(),
                        a.getTarget(),
                        a.getDetails(),
                        a.getCorrelationId(),
                        a.getCreatedAt()
                ))
                .toList();
    }
}
