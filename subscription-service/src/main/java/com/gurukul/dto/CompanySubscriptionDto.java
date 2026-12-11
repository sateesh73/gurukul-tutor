package com.gurukul.dto;

import java.io.Serializable;
import java.time.LocalDateTime;

public record CompanySubscriptionDto(
        String subscriptionId,
        Long companyId,
        String productCode,
        SubscriptionStatus status,
        LocalDateTime startDate,
        LocalDateTime endDate,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) implements Serializable {
}
