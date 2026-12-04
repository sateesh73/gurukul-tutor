package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;

public record SendChatMessageRequest(
        @NotBlank(message = "Message content is required")
        String content
) {
}
