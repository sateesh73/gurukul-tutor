package com.gurukul.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record UpsertQuizRequest(
        String courseId,

        @NotBlank(message = "Quiz title is required")
        String title,

        String description,

        String category,

        List<String> tags,

        QuizStatus status,

        @Min(value = 1, message = "Duration must be at least 1 minute")
        int durationMinutes,

        @DecimalMin(value = "0.0", message = "Passing percentage must be >= 0")
        @DecimalMax(value = "100.0", message = "Passing percentage must be <= 100")
        double passingPercentage,

        @Min(value = 0, message = "Max attempts must be >= 0 (0 = unlimited)")
        int maxAttempts,

        @DecimalMin(value = "0.0", message = "Negative marking factor must be >= 0")
        @DecimalMax(value = "1.0", message = "Negative marking factor must be <= 1")
        double negativeMarkingFactor,

        boolean shuffleQuestions,

        boolean shuffleOptions,

        Boolean showResultsImmediately,

        @NotEmpty(message = "Quiz must contain at least one MCQ question")
        List<@Valid QuizQuestionDto> questions
) {
}
