package com.gurukul.dto;

public record AccessCheckResponse(
        String productCode,
        String itemId,
        boolean hasAccess
) {
}
