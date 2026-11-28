package com.gurukul.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpsertLessonRequest(
        String lessonId,

        @NotBlank(message = "Lesson title is required")
        String title,

        @NotNull(message = "Lesson type is required")
        LessonType type,

        @Min(value = 0, message = "Duration must be non-negative")
        int durationMinutes,

        boolean preview,

        String textContent,

        String videoUrl
) {
}
