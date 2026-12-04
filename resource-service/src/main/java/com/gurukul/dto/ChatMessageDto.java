package com.gurukul.dto;

import java.time.Instant;

public record ChatMessageDto(
        String messageId,
        String roomId,
        Long companyId,
        String senderUserId,
        String senderUsername,
        String senderRole,
        String content,
        String courseId,
        Instant createdAt
) {
}
