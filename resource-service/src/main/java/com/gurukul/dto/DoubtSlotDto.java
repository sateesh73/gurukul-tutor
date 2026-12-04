package com.gurukul.dto;

import java.time.Instant;
import java.time.LocalDate;

public record DoubtSlotDto(
        String slotId,
        Long companyId,
        String teacherUserId,
        String teacherUsername,
        String courseId,
        String courseTitle,
        LocalDate slotDate,
        String startTime,
        String endTime,
        String topic,
        String status,
        String bookedByUserId,
        String bookedByUsername,
        String meetingRoom,
        Instant createdAt
) {
}
