package com.gurukul.dto;

import java.util.List;
import java.util.Map;

public record QuizReviewSummaryDto(
        String quizId,
        double averageRating,
        long totalReviews,
        Map<DifficultyRating, Long> difficultyDistribution,
        List<QuizReviewDto> reviews
) {
}
