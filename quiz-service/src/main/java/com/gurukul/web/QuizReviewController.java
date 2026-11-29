package com.gurukul.web;

import com.gurukul.dto.CreateReviewRequest;
import com.gurukul.dto.QuizReviewDto;
import com.gurukul.dto.QuizReviewSummaryDto;
import com.gurukul.dto.TeacherReviewResponseRequest;
import com.gurukul.review.QuizReviewService;
import com.gurukul.security.QuizSecurityService;
import com.gurukul.security.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for quiz feedback, ratings, difficulty reviews, and teacher responses.
 */
@RestController
@RequestMapping("/api/v1/quizzes/{quizId}/reviews")
@RequiredArgsConstructor
@Validated
public class QuizReviewController {

    private final QuizReviewService reviewService;
    private final QuizSecurityService quizSecurity;

    @PostMapping
    public ResponseEntity<QuizReviewDto> submitReview(
            Authentication authentication,
            @PathVariable String quizId,
            @Valid @RequestBody CreateReviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reviewService.submitOrUpdateReview(
                UserContext.requireCompanyId(authentication),
                quizId,
                UserContext.extractUserId(authentication),
                UserContext.extractUsername(authentication),
                request));
    }

    @GetMapping
    public ResponseEntity<QuizReviewSummaryDto> getReviews(
            Authentication authentication,
            @PathVariable String quizId) {
        return ResponseEntity.ok(reviewService.getReviewsForQuiz(
                UserContext.requireCompanyId(authentication),
                quizId));
    }

    @PatchMapping("/{reviewId}/response")
    @PreAuthorize("@quizSecurity.isTeacher(authentication)")
    public ResponseEntity<QuizReviewDto> respondToReview(
            Authentication authentication,
            @PathVariable String quizId,
            @PathVariable String reviewId,
            @Valid @RequestBody TeacherReviewResponseRequest request) {
        return ResponseEntity.ok(reviewService.addTeacherResponse(
                UserContext.requireCompanyId(authentication),
                quizId,
                reviewId,
                UserContext.extractUserId(authentication),
                UserContext.extractUsername(authentication),
                request));
    }

    @DeleteMapping("/{reviewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteReview(
            Authentication authentication,
            @PathVariable String quizId,
            @PathVariable String reviewId) {
        reviewService.deleteReview(
                UserContext.requireCompanyId(authentication),
                quizId,
                reviewId,
                UserContext.extractUserId(authentication),
                quizSecurity.isTeacher(authentication));
    }
}
