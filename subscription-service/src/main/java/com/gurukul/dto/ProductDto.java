package com.gurukul.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ProductDto(
        String productId,
        String productCode,
        String name,
        String description,
        BigDecimal monthlyPrice,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) implements Serializable {
}
