package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;

public record CodeRunRequest(
        String language,
        Integer languageId,
        @NotBlank(message = "Source code is required")
        String sourceCode,
        String stdin,
        String expectedOutput
) {
}
