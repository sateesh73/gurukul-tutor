package com.gurukul.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public record QuizAttemptResultDto(
        String attemptId,
        String quizId,
        String quizTitle,
        String userId,
        String username,
        int attemptNumber,
        AttemptStatus status,
        boolean resultsVisible,
        Double earnedMarks,
        Integer totalMarks,
        Double percentage,
        Boolean passed,
        Integer correctCount,
        Integer wrongCount,
        Integer unansweredCount,
        long timeTakenSeconds,
        LocalDateTime startedAt,
        LocalDateTime submittedAt,
        List<QuestionResultDto> questionResults
) {
    public record QuestionResultDto(
            String questionId,
            String prompt,
            Set<String> selectedOptionIds,
            Set<String> correctOptionIds,
            boolean correct,
            double earnedMarks,
            int maxMarks,
            String explanation
    ) {
    }
}
