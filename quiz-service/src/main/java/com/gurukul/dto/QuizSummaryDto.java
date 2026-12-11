package com.gurukul.dto;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

public record QuizSummaryDto(
        String quizId,
        Long companyId,
        String createdByUsername,
        String courseId,
        String title,
        String description,
        String category,
        List<String> tags,
        QuizStatus status,
        int durationMinutes,
        double passingPercentage,
        int maxAttempts,
        int totalMarks,
        int questionCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) implements Serializable {
}
