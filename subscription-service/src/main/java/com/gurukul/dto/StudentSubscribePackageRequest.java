package com.gurukul.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record StudentSubscribePackageRequest(
        @NotBlank(message = "Product code is required")
        String productCode,

        @NotNull(message = "Subscription package is required")
        SubscriptionPackage subscriptionPackage,

        @Min(value = 1, message = "Duration must be at least 1 day")
        Integer durationDays
) {
}
