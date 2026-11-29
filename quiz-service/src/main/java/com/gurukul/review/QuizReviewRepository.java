package com.gurukul.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface QuizReviewRepository extends MongoRepository<QuizReview, String> {

    Optional<QuizReview> findByReviewIdAndCompanyIdAndQuizId(String reviewId, Long companyId, String quizId);

    Optional<QuizReview> findByCompanyIdAndQuizIdAndUserId(Long companyId, String quizId, String userId);

    List<QuizReview> findByCompanyIdAndQuizIdOrderByCreatedAtDesc(Long companyId, String quizId);

    Page<QuizReview> findByCompanyIdAndQuizIdOrderByCreatedAtDesc(Long companyId, String quizId, Pageable pageable);
}
