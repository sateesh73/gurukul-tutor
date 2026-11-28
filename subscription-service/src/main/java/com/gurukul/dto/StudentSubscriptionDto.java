package com.gurukul.dto;

import java.time.LocalDateTime;
import java.util.Set;

public record StudentSubscriptionDto(
        String subscriptionId,
        String userId,
        Long companyId,
        String productCode,
        SubscriptionPackage activePackage,
        SubscriptionStatus status,
        LocalDateTime packageStartDate,
        LocalDateTime packageEndDate,
        Set<String> purchasedItemIds,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
