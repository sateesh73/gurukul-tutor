package com.gurukul.dto;

import jakarta.validation.constraints.NotNull;

import java.util.Map;
import java.util.Set;

public record SaveAnswersRequest(
        @NotNull(message = "Answers map is required")
        Map<String, Set<String>> answers
) {
}
