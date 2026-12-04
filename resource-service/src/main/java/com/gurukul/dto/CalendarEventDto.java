package com.gurukul.dto;

import java.time.Instant;
import java.time.LocalDate;

public record CalendarEventDto(
        String eventId,
        Long companyId,
        String userId,
        String username,
        String title,
        String description,
        LocalDate eventDate,
        String startTime,
        String endTime,
        String eventType,
        AttendanceMode mode,
        String courseId,
        String courseTitle,
        String linkedNoteId,
        String linkedNotePath,
        Instant createdAt,
        Instant updatedAt
) {
}
