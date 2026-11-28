package com.gurukul.dto;

public record CourseAccessResponse(
        String courseId,
        boolean hasAccess
) {
}
