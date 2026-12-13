package com.gurukul.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateCheckoutRequest(
        @NotBlank String productCode,
        @NotNull SubscriptionPackage subscriptionPackage,
        @Min(1) int durationDays,
        String paymentMethod
) {}
