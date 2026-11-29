package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;

public record TeacherReviewResponseRequest(
        @NotBlank(message = "Response text is required")
        String teacherResponse
) {
}
