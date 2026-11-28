package com.gurukul.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PurchaseOrderDto(
        String orderId,
        String userId,
        Long companyId,
        String orderType,
        String referenceId,
        BigDecimal amount,
        String status,
        LocalDateTime createdAt
) {
}
