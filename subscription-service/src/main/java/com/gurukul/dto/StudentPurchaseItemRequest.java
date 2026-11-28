package com.gurukul.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;

public record StudentPurchaseItemRequest(
        @NotBlank(message = "Product code is required")
        String productCode,

        @NotBlank(message = "Item ID is required")
        String itemId,

        @DecimalMin(value = "0.0", inclusive = true, message = "Amount must be non-negative")
        BigDecimal amount
) {
}
