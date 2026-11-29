package com.gurukul.dto;

public record QuizAnalyticsDto(
        String quizId,
        String quizTitle,
        int totalAttempts,
        int passedAttempts,
        double passRatePercentage,
        double averagePercentage,
        double highestPercentage,
        double lowestPercentage,
        double averageTimeTakenSeconds
) {
}
