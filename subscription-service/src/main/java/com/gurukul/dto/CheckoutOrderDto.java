package com.gurukul.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CheckoutOrderDto(
        String orderId,
        String productCode,
        String subscriptionPackage,
        int durationDays,
        BigDecimal amount,
        String paymentMethod,
        String status,
        String invoiceNumber,
        LocalDateTime createdAt
) {}
