package com.gurukul.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public record ResourceToolDto(
        String resourceId,
        Long companyId,
        String title,
        String description,
        ToolType toolType,
        String productCode,
        SubscriptionPackage subscriptionPackage,
        String targetAudience,
        BigDecimal price,
        boolean sellable,
        Map<String, Object> payload,
        String createdBy,
        Instant createdAt,
        Instant updatedAt
) {
}
