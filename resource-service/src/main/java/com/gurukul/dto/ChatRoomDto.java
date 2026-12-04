package com.gurukul.dto;

import java.time.Instant;
import java.util.Set;

public record ChatRoomDto(
        String roomId,
        Long companyId,
        String name,
        ChatRoomType roomType,
        String courseId,
        String courseTitle,
        String createdByUserId,
        String createdByUsername,
        Set<String> memberUserIds,
        Set<String> memberUsernames,
        String rocketChatRoomId,
        String rocketChatRoomName,
        Instant createdAt,
        Instant updatedAt
) {
}
