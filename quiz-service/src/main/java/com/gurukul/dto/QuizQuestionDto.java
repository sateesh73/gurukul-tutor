package com.gurukul.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serializable;
import java.util.List;
import java.util.Set;

public record QuizQuestionDto(
        String questionId,

        @NotBlank(message = "Question prompt is required")
        String prompt,

        @NotNull(message = "Question type is required")
        QuestionType type,

        @NotEmpty(message = "Options are required")
        @Size(min = 2, message = "At least 2 options are required")
        List<@Valid QuizOptionDto> options,

        Set<String> correctOptionIds,

        @Min(value = 1, message = "Marks must be at least 1")
        int marks,

        String explanation
) implements Serializable {
}
