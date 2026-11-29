package com.gurukul.attempt;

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
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class QuizAttemptService {

    private static final long EXPIRY_GRACE_SECONDS = 15L;

    private final QuizAttemptRepository attemptRepository;
    private final QuizService quizService;

    public QuizAttemptStartDto startOrResumeAttempt(Long companyId, String quizId, String userId, String username) {
        Quiz quiz = quizService.getQuizEntity(companyId, quizId);
        if (quiz.getStatus() != QuizStatus.PUBLISHED) {
            throw new BadRequestException("Quiz is not published for attempts.");
        }

        LocalDateTime now = LocalDateTime.now();

        Optional<QuizAttempt> inProgress = attemptRepository
                .findFirstByCompanyIdAndQuizIdAndUserIdAndStatusOrderByStartedAtDesc(
                        companyId, quizId, userId, AttemptStatus.IN_PROGRESS);

        if (inProgress.isPresent()) {
            QuizAttempt active = inProgress.get();
            if (!now.isAfter(active.getExpiresAt().plusSeconds(EXPIRY_GRACE_SECONDS))) {
                return toStartDto(quiz, active);
            }
            // Auto-finalize expired attempt before starting a new one
            finalizeAttempt(quiz, active, AttemptStatus.TIMED_OUT, active.getExpiresAt());
        }

        long completedCount = attemptRepository.countByCompanyIdAndQuizIdAndUserIdAndStatusIn(
                companyId, quizId, userId, List.of(AttemptStatus.SUBMITTED, AttemptStatus.TIMED_OUT));

        if (quiz.getMaxAttempts() > 0 && completedCount >= quiz.getMaxAttempts()) {
            throw new BadRequestException("Maximum attempts (" + quiz.getMaxAttempts() + ") reached for this quiz.");
        }

        QuizAttempt attempt = QuizAttempt.builder()
                .companyId(companyId)
                .quizId(quizId)
                .quizTitle(quiz.getTitle())
                .userId(userId)
                .username(username)
                .attemptNumber((int) completedCount + 1)
                .status(AttemptStatus.IN_PROGRESS)
                .answers(new HashMap<>())
                .totalMarks(quiz.getTotalMarks())
                .startedAt(now)
                .expiresAt(now.plusMinutes(quiz.getDurationMinutes()))
                .build();

        return toStartDto(quiz, attemptRepository.save(attempt));
    }

    public QuizAttemptStartDto saveAnswers(
            Long companyId, String quizId, String attemptId, String userId, SaveAnswersRequest request) {
        Quiz quiz = quizService.getQuizEntity(companyId, quizId);
        QuizAttempt attempt = getOwnedAttempt(companyId, quizId, attemptId, userId);

        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            throw new BadRequestException("Cannot update answers for a completed attempt.");
        }

        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(attempt.getExpiresAt().plusSeconds(EXPIRY_GRACE_SECONDS))) {
            finalizeAttempt(quiz, attempt, AttemptStatus.TIMED_OUT, attempt.getExpiresAt());
            throw new BadRequestException("Quiz timer has expired. Your attempt has been auto-submitted.");
        }

        Map<String, Set<String>> merged = new HashMap<>(attempt.getAnswers());
        if (request.answers() != null) {
            request.answers().forEach((qId, opts) ->
                    merged.put(qId, opts != null ? new LinkedHashSet<>(opts) : Set.of()));
        }
        attempt.setAnswers(merged);
        return toStartDto(quiz, attemptRepository.save(attempt));
    }

    public QuizAttemptResultDto submitAttempt(
            Long companyId, String quizId, String attemptId, String userId, SaveAnswersRequest finalAnswers) {
        Quiz quiz = quizService.getQuizEntity(companyId, quizId);
        QuizAttempt attempt = getOwnedAttempt(companyId, quizId, attemptId, userId);

        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            return buildResultDto(quiz, attempt);
        }

        if (finalAnswers != null && finalAnswers.answers() != null) {
            Map<String, Set<String>> merged = new HashMap<>(attempt.getAnswers());
            finalAnswers.answers().forEach((qId, opts) ->
                    merged.put(qId, opts != null ? new LinkedHashSet<>(opts) : Set.of()));
            attempt.setAnswers(merged);
        }

        LocalDateTime now = LocalDateTime.now();
        AttemptStatus finalStatus = now.isAfter(attempt.getExpiresAt().plusSeconds(EXPIRY_GRACE_SECONDS))
                ? AttemptStatus.TIMED_OUT
                : AttemptStatus.SUBMITTED;

        QuizAttempt saved = finalizeAttempt(quiz, attempt, finalStatus, now);
        return buildResultDto(quiz, saved);
    }

    public List<QuizAttemptResultDto> getMyQuizAttempts(Long companyId, String quizId, String userId) {
        Quiz quiz = quizService.getQuizEntity(companyId, quizId);
        return attemptRepository.findByCompanyIdAndQuizIdAndUserIdOrderByAttemptNumberDesc(companyId, quizId, userId)
                .stream()
                .filter(a -> a.getStatus() != AttemptStatus.IN_PROGRESS)
                .map(a -> buildResultDto(quiz, a))
                .toList();
    }

    public List<QuizAttemptResultDto> getAllMyAttempts(Long companyId, String userId) {
        return attemptRepository.findByCompanyIdAndUserIdOrderByStartedAtDesc(companyId, userId)
                .stream()
                .filter(a -> a.getStatus() != AttemptStatus.IN_PROGRESS)
                .map(a -> new QuizAttemptResultDto(
                        a.getAttemptId(),
                        a.getQuizId(),
                        a.getQuizTitle(),
                        a.getUserId(),
                        a.getUsername(),
                        a.getAttemptNumber(),
                        a.getStatus(),
                        a.getEarnedMarks(),
                        a.getTotalMarks(),
                        a.getPercentage(),
                        a.isPassed(),
                        a.getCorrectCount(),
                        a.getWrongCount(),
                        a.getUnansweredCount(),
                        a.getTimeTakenSeconds(),
                        a.getStartedAt(),
                        a.getSubmittedAt(),
                        List.of()
                ))
                .toList();
    }

    public QuizAnalyticsDto getQuizAnalytics(Long companyId, String quizId, String teacherUserId) {
        Quiz quiz = quizService.getOwnedQuiz(companyId, quizId, teacherUserId);
        List<QuizAttempt> completed = attemptRepository
                .findByCompanyIdAndQuizIdOrderBySubmittedAtDesc(companyId, quizId)
                .stream()
                .filter(a -> a.getStatus() != AttemptStatus.IN_PROGRESS)
                .toList();

        if (completed.isEmpty()) {
            return new QuizAnalyticsDto(quizId, quiz.getTitle(), 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0);
        }

        int total = completed.size();
        int passed = (int) completed.stream().filter(QuizAttempt::isPassed).count();
        double passRate = round2((passed * 100.0) / total);
        double avgPct = round2(completed.stream().mapToDouble(QuizAttempt::getPercentage).average().orElse(0.0));
        double maxPct = completed.stream().mapToDouble(QuizAttempt::getPercentage).max().orElse(0.0);
        double minPct = completed.stream().mapToDouble(QuizAttempt::getPercentage).min().orElse(0.0);
        double avgTime = round2(completed.stream().mapToLong(QuizAttempt::getTimeTakenSeconds).average().orElse(0.0));

        return new QuizAnalyticsDto(quizId, quiz.getTitle(), total, passed, passRate, avgPct, maxPct, minPct, avgTime);
    }

    private QuizAttempt finalizeAttempt(Quiz quiz, QuizAttempt attempt, AttemptStatus status, LocalDateTime submittedAt) {
        double earned = 0.0;
        int correctCount = 0;
        int wrongCount = 0;
        int unansweredCount = 0;

        for (Quiz.QuizQuestion q : quiz.getQuestions()) {
            Set<String> selected = attempt.getAnswers().getOrDefault(q.getQuestionId(), Set.of());
            if (selected.isEmpty()) {
                unansweredCount++;
            } else if (selected.equals(q.getCorrectOptionIds())) {
                correctCount++;
                earned += q.getMarks();
            } else {
                wrongCount++;
                if (quiz.getNegativeMarkingFactor() > 0) {
                    earned -= q.getMarks() * quiz.getNegativeMarkingFactor();
                }
            }
        }

        earned = Math.max(0.0, round2(earned));
        int totalMarks = quiz.getTotalMarks();
        double percentage = totalMarks > 0 ? round2((earned / totalMarks) * 100.0) : 0.0;
        boolean passed = percentage >= quiz.getPassingPercentage();
        long timeTaken = Math.max(0L, Duration.between(attempt.getStartedAt(), submittedAt).getSeconds());

        attempt.setStatus(status);
        attempt.setEarnedMarks(earned);
        attempt.setTotalMarks(totalMarks);
        attempt.setPercentage(percentage);
        attempt.setPassed(passed);
        attempt.setCorrectCount(correctCount);
        attempt.setWrongCount(wrongCount);
        attempt.setUnansweredCount(unansweredCount);
        attempt.setSubmittedAt(submittedAt);
        attempt.setTimeTakenSeconds(timeTaken);

        return attemptRepository.save(attempt);
    }

    private QuizAttemptResultDto buildResultDto(Quiz quiz, QuizAttempt attempt) {
        List<QuizAttemptResultDto.QuestionResultDto> breakdown = List.of();
        if (quiz.isShowResultsImmediately()) {
            breakdown = quiz.getQuestions().stream().map(q -> {
                Set<String> selected = attempt.getAnswers().getOrDefault(q.getQuestionId(), Set.of());
                boolean isCorrect = !selected.isEmpty() && selected.equals(q.getCorrectOptionIds());
                double qEarned = isCorrect
                        ? q.getMarks()
                        : (!selected.isEmpty() && quiz.getNegativeMarkingFactor() > 0
                                ? round2(-q.getMarks() * quiz.getNegativeMarkingFactor())
                                : 0.0);
                return new QuizAttemptResultDto.QuestionResultDto(
                        q.getQuestionId(),
                        q.getPrompt(),
                        selected,
                        q.getCorrectOptionIds(),
                        isCorrect,
                        qEarned,
                        q.getMarks(),
                        q.getExplanation()
                );
            }).toList();
        }

        return new QuizAttemptResultDto(
                attempt.getAttemptId(),
                attempt.getQuizId(),
                attempt.getQuizTitle(),
                attempt.getUserId(),
                attempt.getUsername(),
                attempt.getAttemptNumber(),
                attempt.getStatus(),
                attempt.getEarnedMarks(),
                attempt.getTotalMarks(),
                attempt.getPercentage(),
                attempt.isPassed(),
                attempt.getCorrectCount(),
                attempt.getWrongCount(),
                attempt.getUnansweredCount(),
                attempt.getTimeTakenSeconds(),
                attempt.getStartedAt(),
                attempt.getSubmittedAt(),
                breakdown
        );
    }

    private QuizAttemptStartDto toStartDto(Quiz quiz, QuizAttempt attempt) {
        List<Quiz.QuizQuestion> questions = new ArrayList<>(quiz.getQuestions());
        if (quiz.isShuffleQuestions()) {
            Collections.shuffle(questions);
        }

        List<QuizQuestionDto> sanitized = questions.stream().map(q -> {
            List<QuizOptionDto> opts = new ArrayList<>(q.getOptions().stream()
                    .map(o -> new QuizOptionDto(o.getOptionId(), o.getText()))
                    .toList());
            if (quiz.isShuffleOptions()) {
                Collections.shuffle(opts);
            }
            return new QuizQuestionDto(
                    q.getQuestionId(),
                    q.getPrompt(),
                    q.getType(),
                    opts,
                    Set.of(),
                    q.getMarks(),
                    null
            );
        }).toList();

        return new QuizAttemptStartDto(
                attempt.getAttemptId(),
                quiz.getQuizId(),
                quiz.getTitle(),
                attempt.getAttemptNumber(),
                quiz.getDurationMinutes(),
                quiz.getTotalMarks(),
                quiz.getPassingPercentage(),
                attempt.getStartedAt(),
                attempt.getExpiresAt(),
                sanitized,
                attempt.getAnswers()
        );
    }

    private QuizAttempt getOwnedAttempt(Long companyId, String quizId, String attemptId, String userId) {
        QuizAttempt attempt = attemptRepository.findByAttemptIdAndCompanyId(attemptId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Attempt not found: " + attemptId));
        if (!Objects.equals(attempt.getQuizId(), quizId)) {
            throw new ResourceNotFoundException("Attempt not found for quiz: " + quizId);
        }
        if (!Objects.equals(attempt.getUserId(), userId)) {
            throw new AccessDeniedException("Access denied: You can only access your own quiz attempts.");
        }
        return attempt;
    }

    private static double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
