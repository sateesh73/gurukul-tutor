package com.gurukul.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BulkAssignRequest(
        @NotEmpty(message = "At least one userId is required")
        List<String> userIds,

        SubscriptionPackage subscriptionPackage,

        String courseId,

        @Min(value = 1, message = "Duration must be at least 1 day")
        Integer durationDays
) {
}
