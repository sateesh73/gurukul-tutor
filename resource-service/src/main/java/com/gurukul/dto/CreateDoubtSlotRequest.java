package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record CreateDoubtSlotRequest(
        String courseId,
        String courseTitle,
        @NotNull(message = "Slot date is required")
        LocalDate slotDate,
        @NotBlank(message = "Start time is required")
        String startTime,
        @NotBlank(message = "End time is required")
        String endTime,
        String topic
) {
}
