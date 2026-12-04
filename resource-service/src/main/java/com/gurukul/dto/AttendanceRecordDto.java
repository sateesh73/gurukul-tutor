package com.gurukul.dto;

import java.time.Instant;
import java.time.LocalDate;

public record AttendanceRecordDto(
        String recordId,
        Long companyId,
        String courseId,
        String courseTitle,
        LocalDate sessionDate,
        AttendanceMode mode,
        String studentUserId,
        String studentUsername,
        AttendanceStatus status,
        String markedBy,
        String remarks,
        Instant createdAt,
        Instant updatedAt
) {
}
