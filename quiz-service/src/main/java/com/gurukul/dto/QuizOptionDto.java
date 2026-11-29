package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;

public record QuizOptionDto(
        String optionId,

        @NotBlank(message = "Option text is required")
        String text
) {
}
