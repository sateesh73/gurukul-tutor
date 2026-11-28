package com.gurukul.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record UpsertPackagePlanRequest(
        @NotNull(message = "Subscription package is required")
        SubscriptionPackage subscriptionPackage,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.0", inclusive = true, message = "Price must be non-negative")
        BigDecimal price,

        @Min(value = 1, message = "Duration must be at least 1 day")
        int durationDays,

        boolean active
) {
}
