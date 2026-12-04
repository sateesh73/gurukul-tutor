package com.gurukul.dto;

public record VideoSessionDto(
        String jitsiUrl,
        String roomName,
        String jwt,
        String displayName,
        boolean moderator
) {
}
