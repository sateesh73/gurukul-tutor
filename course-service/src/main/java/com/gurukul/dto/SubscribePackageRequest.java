package com.gurukul.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SubscribePackageRequest(
        @NotNull(message = "Subscription package is required")
        SubscriptionPackage subscriptionPackage,

        @Min(value = 1, message = "Duration must be at least 1 day")
        Integer durationDays
) {
}
