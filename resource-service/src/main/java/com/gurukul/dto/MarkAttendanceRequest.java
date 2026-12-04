package com.gurukul.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public record MarkAttendanceRequest(
        @NotBlank(message = "Course ID is required")
        String courseId,
        String courseTitle,
        @NotNull(message = "Session date is required")
        LocalDate sessionDate,
        @NotNull(message = "Attendance mode is required")
        AttendanceMode mode,
        @NotEmpty(message = "At least one student entry is required")
        @Valid
        List<StudentAttendanceEntry> entries
) {
    public record StudentAttendanceEntry(
            @NotBlank(message = "Student user ID is required")
            String studentUserId,
            @NotBlank(message = "Student username is required")
            String studentUsername,
            @NotNull(message = "Attendance status is required")
            AttendanceStatus status,
            String remarks
    ) {
    }
}
