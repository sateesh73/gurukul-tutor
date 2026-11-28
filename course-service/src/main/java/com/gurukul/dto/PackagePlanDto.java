package com.gurukul.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PackagePlanDto(
        String planId,
        Long companyId,
        SubscriptionPackage subscriptionPackage,
        BigDecimal price,
        int durationDays,
        boolean active,
        LocalDateTime updatedAt
) {
}
