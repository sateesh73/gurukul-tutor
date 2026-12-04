package com.gurukul.dto;

import java.time.Instant;

public record NotificationDto(
        String notificationId,
        Long companyId,
        String recipientUserId,
        String recipientUsername,
        String type,
        String title,
        String message,
        String linkPath,
        boolean read,
        Instant createdAt
) {
}
