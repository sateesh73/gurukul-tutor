package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;

import java.io.Serializable;

public record QuizOptionDto(
        String optionId,

        @NotBlank(message = "Option text is required")
        String text
) implements Serializable {
}
