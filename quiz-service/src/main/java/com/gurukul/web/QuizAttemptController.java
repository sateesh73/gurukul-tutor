package com.gurukul.web;

import com.gurukul.attempt.QuizAttemptService;
import com.gurukul.dto.QuizAnalyticsDto;
import com.gurukul.dto.QuizAttemptResultDto;
import com.gurukul.dto.QuizAttemptStartDto;
import com.gurukul.dto.SaveAnswersRequest;
import com.gurukul.security.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for timed MCQ exam attempts, auto-save, scoring, and teacher analytics.
 */
@RestController
@RequestMapping("/api/v1/quizzes")
@RequiredArgsConstructor
@Validated
public class QuizAttemptController {

    private final QuizAttemptService attemptService;

    @PostMapping("/{quizId}/attempts/start")
    public ResponseEntity<QuizAttemptStartDto> startAttempt(
            Authentication authentication,
            @PathVariable String quizId) {
        return ResponseEntity.ok(attemptService.startOrResumeAttempt(
                UserContext.requireCompanyId(authentication),
                quizId,
                UserContext.extractUserId(authentication),
                UserContext.extractUsername(authentication),
                UserContext.hasStaffRole(authentication)));
    }

    @PutMapping("/{quizId}/attempts/{attemptId}/answers")
    public ResponseEntity<QuizAttemptStartDto> saveAnswers(
            Authentication authentication,
            @PathVariable String quizId,
            @PathVariable String attemptId,
            @Valid @RequestBody SaveAnswersRequest request) {
        return ResponseEntity.ok(attemptService.saveAnswers(
                UserContext.requireCompanyId(authentication),
                quizId,
                attemptId,
                UserContext.extractUserId(authentication),
                request));
    }

    @PostMapping("/{quizId}/attempts/{attemptId}/submit")
    public ResponseEntity<QuizAttemptResultDto> submitAttempt(
            Authentication authentication,
            @PathVariable String quizId,
            @PathVariable String attemptId,
            @RequestBody(required = false) SaveAnswersRequest finalAnswers) {
        return ResponseEntity.ok(attemptService.submitAttempt(
                UserContext.requireCompanyId(authentication),
                quizId,
                attemptId,
                UserContext.extractUserId(authentication),
                finalAnswers));
    }

    @GetMapping("/{quizId}/attempts/me")
    public ResponseEntity<List<QuizAttemptResultDto>> getMyQuizAttempts(
            Authentication authentication,
            @PathVariable String quizId) {
        return ResponseEntity.ok(attemptService.getMyQuizAttempts(
                UserContext.requireCompanyId(authentication),
                quizId,
                UserContext.extractUserId(authentication)));
    }

    @GetMapping("/attempts/me")
    public ResponseEntity<List<QuizAttemptResultDto>> getAllMyAttempts(Authentication authentication) {
        return ResponseEntity.ok(attemptService.getAllMyAttempts(
                UserContext.requireCompanyId(authentication),
                UserContext.extractUserId(authentication)));
    }

    @GetMapping("/{quizId}/analytics")
    @PreAuthorize("@quizSecurity.isTeacher(authentication)")
    public ResponseEntity<QuizAnalyticsDto> getQuizAnalytics(
            Authentication authentication,
            @PathVariable String quizId) {
        return ResponseEntity.ok(attemptService.getQuizAnalytics(
                UserContext.requireCompanyId(authentication),
                quizId,
                UserContext.extractUserId(authentication)));
    }
}
