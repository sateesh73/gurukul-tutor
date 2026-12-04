package com.gurukul.dto;

public record ChatSessionDto(
        boolean rocketChatEnabled,
        String rocketChatUrl,
        String loginToken,
        String username,
        String userId
) {
}
