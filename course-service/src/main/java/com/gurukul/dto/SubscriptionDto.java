package com.gurukul.dto;

import java.time.LocalDateTime;
import java.util.Set;

public record SubscriptionDto(
        String subscriptionId,
        String userId,
        Long companyId,
        SubscriptionPackage activePackage,
        SubscriptionStatus status,
        LocalDateTime packageStartDate,
        LocalDateTime packageEndDate,
        Set<String> purchasedCourseIds,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
