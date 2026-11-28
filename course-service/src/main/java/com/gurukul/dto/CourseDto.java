package com.gurukul.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CourseDto(
        String courseId,
        String name,
        String description,
        BigDecimal price,
        SubscriptionPackage subscriptionPackage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
