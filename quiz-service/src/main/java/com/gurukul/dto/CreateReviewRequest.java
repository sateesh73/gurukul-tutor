package com.gurukul.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateReviewRequest(
        @Min(value = 1, message = "Rating must be between 1 and 5")
        @Max(value = 5, message = "Rating must be between 1 and 5")
        int rating,

        @NotNull(message = "Difficulty rating is required")
        DifficultyRating difficulty,

        @NotBlank(message = "Feedback comment is required")
        String comment
) {
}
