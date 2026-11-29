package com.gurukul.quiz;

import com.gurukul.dto.QuestionType;
import com.gurukul.dto.QuizStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * MongoDB document representing a company-scoped MCQ Quiz / Exam.
 */
@Document(collection = "quizzes")
@CompoundIndexes({
        @CompoundIndex(name = "idx_quiz_company_status", def = "{'companyId': 1, 'status': 1}"),
        @CompoundIndex(name = "idx_quiz_company_course", def = "{'companyId': 1, 'courseId': 1}")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Quiz {

    @Id
    private String quizId;

    private Long companyId;

    private String createdByUserId;

    private String createdByUsername;

    private String courseId;

    private String title;

    private String description;

    private String category;

    @Builder.Default
    private List<String> tags = new ArrayList<>();

    @Builder.Default
    private QuizStatus status = QuizStatus.DRAFT;

    private int durationMinutes;

    private double passingPercentage;

    private int maxAttempts;

    private double negativeMarkingFactor;

    private boolean shuffleQuestions;

    private boolean shuffleOptions;

    @Builder.Default
    private boolean showResultsImmediately = true;

    private int totalMarks;

    private int questionCount;

    @Builder.Default
    private List<QuizQuestion> questions = new ArrayList<>();

    @CreatedDate
    private LocalDateTime createdAt;

    @LastModifiedDate
    private LocalDateTime updatedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuizQuestion {
        private String questionId;
        private String prompt;
        private QuestionType type;
        @Builder.Default
        private List<QuizOption> options = new ArrayList<>();
        private Set<String> correctOptionIds;
        private int marks;
        private String explanation;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuizOption {
        private String optionId;
        private String text;
    }
}
