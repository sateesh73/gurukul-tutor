package com.gurukul.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.io.Serializable;

public record LessonDto(
        @NotBlank(message = "Lesson ID is required")
        String lessonId,

        @NotBlank(message = "Lesson title is required")
        String title,

        @NotNull(message = "Lesson type is required")
        LessonType type,

        @Min(value = 0, message = "Duration must be non-negative")
        int durationMinutes,

        boolean preview,

        String textContent,

        String videoUrl,

        String contentType,

        Long fileSizeBytes
) implements Serializable {
    public LessonDto(String lessonId, String title, LessonType type, int durationMinutes, boolean preview) {
        this(lessonId, title, type, durationMinutes, preview, null, null, null, null);
    }
}
