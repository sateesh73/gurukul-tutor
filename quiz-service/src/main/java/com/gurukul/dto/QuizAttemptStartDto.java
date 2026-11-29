package com.gurukul.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record QuizAttemptStartDto(
        String attemptId,
        String quizId,
        String quizTitle,
        int attemptNumber,
        int durationMinutes,
        int totalMarks,
        double passingPercentage,
        LocalDateTime startedAt,
        LocalDateTime expiresAt,
        List<QuizQuestionDto> questions,
        Map<String, Set<String>> savedAnswers
) {
}
