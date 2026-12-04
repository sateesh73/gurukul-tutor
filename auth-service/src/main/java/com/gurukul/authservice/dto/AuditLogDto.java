package com.gurukul.authservice.dto;

import java.time.Instant;

public record AuditLogDto(
        Long id,
        String action,
        String actorUsername,
        Long companyId,
        String target,
        String details,
        String correlationId,
        Instant createdAt
) {
}
