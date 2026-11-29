package com.gurukul.review;

import com.gurukul.dto.DifficultyRating;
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

/**
 * MongoDB document representing student feedback/review for a quiz, with optional teacher reply.
 */
@Document(collection = "quiz_reviews")
@CompoundIndexes({
        @CompoundIndex(name = "uq_review_company_quiz_user", def = "{'companyId': 1, 'quizId': 1, 'userId': 1}", unique = true)
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuizReview {

    @Id
    private String reviewId;

    private Long companyId;

    private String quizId;

    private String userId;

    private String username;

    private int rating;

    private DifficultyRating difficulty;

    private String comment;

    private String teacherResponse;

    private String respondedByUsername;

    private LocalDateTime respondedAt;

    @CreatedDate
    private LocalDateTime createdAt;

    @LastModifiedDate
    private LocalDateTime updatedAt;
}
