package com.gurukul.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateCourseRequest(
        @NotBlank(message = "Course name is required")
        String name,

        String description,

        @NotNull(message = "Course price is required")
        @DecimalMin(value = "0.0", inclusive = true, message = "Course price must be non-negative")
        BigDecimal price,

        SubscriptionPackage subscriptionPackage
) {
}
