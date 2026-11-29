package com.gurukul.review;

import com.gurukul.dto.*;
import com.gurukul.exception.BadRequestException;
import com.gurukul.exception.ResourceNotFoundException;
import com.gurukul.quiz.Quiz;
import com.gurukul.quiz.QuizService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class QuizReviewService {

    private final QuizReviewRepository reviewRepository;
    private final QuizService quizService;

    public QuizReviewDto submitOrUpdateReview(
            Long companyId, String quizId, String userId, String username, CreateReviewRequest request) {
        Quiz quiz = quizService.getQuizEntity(companyId, quizId);
        if (quiz.getStatus() != QuizStatus.PUBLISHED) {
            throw new BadRequestException("Feedback can only be submitted for published quizzes.");
        }

        QuizReview review = reviewRepository
                .findByCompanyIdAndQuizIdAndUserId(companyId, quizId, userId)
                .orElseGet(() -> QuizReview.builder()
                        .companyId(companyId)
                        .quizId(quizId)
                        .userId(userId)
                        .build());

        review.setUsername(username);
        review.setRating(request.rating());
        review.setDifficulty(request.difficulty());
        review.setComment(request.comment().trim());

        return toDto(reviewRepository.save(review));
    }

    public QuizReviewDto addTeacherResponse(
            Long companyId, String quizId, String reviewId, String teacherUserId, String teacherUsername,
            TeacherReviewResponseRequest request) {
        quizService.getOwnedQuiz(companyId, quizId, teacherUserId);
        QuizReview review = reviewRepository.findByReviewIdAndCompanyIdAndQuizId(reviewId, companyId, quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + reviewId));

        review.setTeacherResponse(request.teacherResponse().trim());
        review.setRespondedByUsername(teacherUsername);
        review.setRespondedAt(LocalDateTime.now());
        return toDto(reviewRepository.save(review));
    }

    public QuizReviewSummaryDto getReviewsForQuiz(Long companyId, String quizId) {
        quizService.getQuizEntity(companyId, quizId);
        List<QuizReview> reviews = reviewRepository.findByCompanyIdAndQuizIdOrderByCreatedAtDesc(companyId, quizId);

        double avg = reviews.isEmpty()
                ? 0.0
                : BigDecimal.valueOf(reviews.stream().mapToInt(QuizReview::getRating).average().orElse(0.0))
                        .setScale(2, RoundingMode.HALF_UP)
                        .doubleValue();

        Map<DifficultyRating, Long> distribution = new EnumMap<>(DifficultyRating.class);
        for (DifficultyRating d : DifficultyRating.values()) {
            distribution.put(d, reviews.stream().filter(r -> r.getDifficulty() == d).count());
        }

        return new QuizReviewSummaryDto(
                quizId,
                avg,
                reviews.size(),
                distribution,
                reviews.stream().map(this::toDto).toList()
        );
    }

    public void deleteReview(Long companyId, String quizId, String reviewId, String userId, boolean isTeacher) {
        QuizReview review = reviewRepository.findByReviewIdAndCompanyIdAndQuizId(reviewId, companyId, quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + reviewId));

        boolean isAuthor = Objects.equals(review.getUserId(), userId);
        if (!isAuthor) {
            if (!isTeacher) {
                throw new AccessDeniedException("Access denied: You can only delete your own review.");
            }
            quizService.getOwnedQuiz(companyId, quizId, userId);
        }
        reviewRepository.delete(review);
    }

    private QuizReviewDto toDto(QuizReview r) {
        return new QuizReviewDto(
                r.getReviewId(),
                r.getQuizId(),
                r.getCompanyId(),
                r.getUserId(),
                r.getUsername(),
                r.getRating(),
                r.getDifficulty(),
                r.getComment(),
                r.getTeacherResponse(),
                r.getRespondedByUsername(),
                r.getRespondedAt(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }
}
