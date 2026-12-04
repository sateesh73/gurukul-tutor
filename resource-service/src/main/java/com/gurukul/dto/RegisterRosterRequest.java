package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;

public record RegisterRosterRequest(
        @NotBlank(message = "Course ID is required")
        String courseId,
        String courseTitle,
        String studentUserId,
        String studentUsername,
        String enrolledVia
) {
}
