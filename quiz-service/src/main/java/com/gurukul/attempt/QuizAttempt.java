package com.gurukul.attempt;

import com.gurukul.dto.AttemptStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * MongoDB document representing a student's timed MCQ exam attempt and computed score.
 */
@Document(collection = "quiz_attempts")
@CompoundIndexes({
        @CompoundIndex(name = "idx_attempt_company_quiz_user", def = "{'companyId': 1, 'quizId': 1, 'userId': 1}"),
        @CompoundIndex(name = "idx_attempt_company_user", def = "{'companyId': 1, 'userId': 1, 'submittedAt': -1}")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuizAttempt {

    @Id
    private String attemptId;

    private Long companyId;

    private String quizId;

    private String quizTitle;

    private String userId;

    private String username;

    private int attemptNumber;

    private AttemptStatus status;

    /**
     * Map of questionId -> selected optionIds.
     */
    @Builder.Default
    private Map<String, Set<String>> answers = new HashMap<>();

    private double earnedMarks;

    private int totalMarks;

    private double percentage;

    private boolean passed;

    private int correctCount;

    private int wrongCount;

    private int unansweredCount;

    private LocalDateTime startedAt;

    private LocalDateTime expiresAt;

    private LocalDateTime submittedAt;

    private long timeTakenSeconds;
}
