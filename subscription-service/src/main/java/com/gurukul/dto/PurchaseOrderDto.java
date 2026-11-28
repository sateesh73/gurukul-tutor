package com.gurukul.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PurchaseOrderDto(
        String orderId,
        String userId,
        Long companyId,
        String subscriptionType,
        String productCode,
        String referenceId,
        BigDecimal amount,
        String status,
        LocalDateTime createdAt
) {
}
