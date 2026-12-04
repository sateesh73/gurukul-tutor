package com.gurukul.dto;

import java.time.Instant;

public record CourseRosterDto(
        String rosterId,
        Long companyId,
        String courseId,
        String courseTitle,
        String studentUserId,
        String studentUsername,
        String enrolledVia,
        Instant enrolledAt
) {
}
