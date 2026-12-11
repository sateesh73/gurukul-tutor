package com.gurukul.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import java.io.Serializable;
import java.util.List;

public record CourseModuleDto(
        @NotBlank(message = "Module ID is required")
        String moduleId,

        @NotBlank(message = "Module title is required")
        String title,

        int orderIndex,

        List<@Valid LessonDto> lessons
) implements Serializable {
}
