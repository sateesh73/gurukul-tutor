package com.gurukul.dto;

public record WhiteboardSessionDto(
        String wboUrl,
        String roomName,
        String token,
        String role
) {
}
