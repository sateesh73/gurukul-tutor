package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.Map;

public record CreateResourceToolRequest(
        @NotBlank String title,
        String description,
        @NotNull ToolType toolType,
        String productCode,
        SubscriptionPackage subscriptionPackage,
        String targetAudience,
        @PositiveOrZero BigDecimal price,
        Boolean sellable,
        Map<String, Object> payload
) {
}
