package com.gurukul.dto;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

public record QuizDto(
        String quizId,
        Long companyId,
        String createdByUserId,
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
        double negativeMarkingFactor,
        boolean shuffleQuestions,
        boolean shuffleOptions,
        boolean showResultsImmediately,
        int totalMarks,
        int questionCount,
        List<QuizQuestionDto> questions,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) implements Serializable {
}
