package com.gurukul.dto;

import java.time.LocalDateTime;

public record QuizReviewDto(
        String reviewId,
        String quizId,
        Long companyId,
        String userId,
        String username,
        int rating,
        DifficultyRating difficulty,
        String comment,
        String teacherResponse,
        String respondedByUsername,
        LocalDateTime respondedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
