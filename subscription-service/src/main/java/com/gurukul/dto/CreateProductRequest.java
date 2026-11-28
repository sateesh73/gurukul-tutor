package com.gurukul.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateProductRequest(
        @NotBlank(message = "Product code is required")
        String productCode,

        @NotBlank(message = "Product name is required")
        String name,

        String description,

        @NotNull(message = "Monthly price is required")
        @DecimalMin(value = "0.0", inclusive = true, message = "Monthly price must be non-negative")
        BigDecimal monthlyPrice,

        boolean active
) {
}
