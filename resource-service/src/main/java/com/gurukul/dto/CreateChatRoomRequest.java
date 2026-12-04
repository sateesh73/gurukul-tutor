package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

public record CreateChatRoomRequest(
        @NotBlank(message = "Room name is required")
        String name,
        ChatRoomType roomType,
        String courseId,
        String courseTitle,
        List<String> memberUsernames
) {
}
