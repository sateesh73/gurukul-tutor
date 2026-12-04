package com.gurukul.dto;

public record MonthlyAttendanceSummaryDto(
        String courseId,
        String courseTitle,
        int year,
        int month,
        String studentUserId,
        String studentUsername,
        int totalSessions,
        int presentCount,
        int lateCount,
        int absentCount,
        int excusedCount,
        double attendancePercentage,
        double maxMarks,
        double suggestedMarks
) {
}
