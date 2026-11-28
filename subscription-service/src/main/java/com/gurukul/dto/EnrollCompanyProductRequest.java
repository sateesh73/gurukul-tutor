package com.gurukul.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record EnrollCompanyProductRequest(
        @NotBlank(message = "Product code is required")
        String productCode,

        @Min(value = 1, message = "Duration must be at least 1 day")
        Integer durationDays
) {
}
