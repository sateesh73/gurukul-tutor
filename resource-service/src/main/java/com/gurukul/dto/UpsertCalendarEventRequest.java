package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record UpsertCalendarEventRequest(
        @NotBlank(message = "Event title is required")
        String title,
        String description,
        @NotNull(message = "Event date is required")
        LocalDate eventDate,
        String startTime,
        String endTime,
        String eventType,
        AttendanceMode mode,
        String courseId,
        String courseTitle,
        String linkedNoteId,
        String linkedNotePath,
        Boolean createLinkedNote
) {
}
