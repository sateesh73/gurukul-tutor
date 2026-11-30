package com.gurukul.attempt;

import com.gurukul.client.CourseClient;
import com.gurukul.client.SubscriptionClient;
import com.gurukul.dto.*;
import com.gurukul.events.QuizEventPublisher;
import com.gurukul.exception.BadRequestException;
import com.gurukul.exception.ResourceNotFoundException;
import com.gurukul.quiz.QuizService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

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
    private final QuizEventPublisher eventPublisher;
    private final CourseClient courseClient;
    private final SubscriptionClient subscriptionClient;

    public QuizAttemptStartDto startOrResumeAttempt(Long companyId, String quizId, String userId, String username) {
        return startOrResumeAttempt(companyId, quizId, userId, username, false);
    }

    public QuizAttemptStartDto startOrResumeAttempt(
            Long companyId, String quizId, String userId, String username, boolean isStaff) {
        QuizDto quiz = quizService.getQuizForInternalUse(companyId, quizId);
        if (quiz.status() != QuizStatus.PUBLISHED) {
            throw new BadRequestException("Quiz is not published for attempts.");
        }

        if (!isStaff && StringUtils.hasText(quiz.courseId())) {
            CourseClient.CourseSummary course = courseClient.getCourseSummary(quiz.courseId());
            String pkg = course != null ? course.subscriptionPackage() : "NONE";
            subscriptionClient.requireStudentCourseAccess(quiz.courseId(), pkg);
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
            finalizeAttempt(quiz, active, AttemptStatus.TIMED_OUT, active.getExpiresAt());
        }

        long completedCount = attemptRepository.countByCompanyIdAndQuizIdAndUserIdAndStatusIn(
                companyId, quizId, userId, List.of(AttemptStatus.SUBMITTED, AttemptStatus.TIMED_OUT));

        if (quiz.maxAttempts() > 0 && completedCount >= quiz.maxAttempts()) {
            throw new BadRequestException("Maximum attempts (" + quiz.maxAttempts() + ") reached for this quiz.");
        }

        List<String> questionOrder = new ArrayList<>(
                quiz.questions().stream().map(QuizQuestionDto::questionId).toList());
        if (quiz.shuffleQuestions()) {
            Collections.shuffle(questionOrder);
        }

        Map<String, List<String>> optionOrders = new LinkedHashMap<>();
        for (QuizQuestionDto q : quiz.questions()) {
            List<String> optIds = new ArrayList<>(
                    q.options().stream().map(QuizOptionDto::optionId).toList());
            if (quiz.shuffleOptions()) {
                Collections.shuffle(optIds);
            }
            optionOrders.put(q.questionId(), optIds);
        }

        QuizAttempt attempt = QuizAttempt.builder()
                .companyId(companyId)
                .quizId(quizId)
                .quizTitle(quiz.title())
                .userId(userId)
                .username(username)
                .attemptNumber((int) completedCount + 1)
                .status(AttemptStatus.IN_PROGRESS)
                .questionOrder(questionOrder)
                .optionOrders(optionOrders)
                .answers(new HashMap<>())
                .totalMarks(quiz.totalMarks())
                .startedAt(now)
                .expiresAt(now.plusMinutes(quiz.durationMinutes()))
                .build();

        return toStartDto(quiz, attemptRepository.save(attempt));
    }

    public QuizAttemptStartDto saveAnswers(
            Long companyId, String quizId, String attemptId, String userId, SaveAnswersRequest request) {
        QuizDto quiz = quizService.getQuizForInternalUse(companyId, quizId);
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
        QuizDto quiz = quizService.getQuizForInternalUse(companyId, quizId);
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
        QuizDto quiz = quizService.getQuizForInternalUse(companyId, quizId);
        return attemptRepository.findByCompanyIdAndQuizIdAndUserIdOrderByAttemptNumberDesc(companyId, quizId, userId)
                .stream()
                .filter(a -> a.getStatus() != AttemptStatus.IN_PROGRESS)
                .map(a -> buildResultDto(quiz, a))
                .toList();
    }

    public List<QuizAttemptResultDto> getAllMyAttempts(Long companyId, String userId) {
        List<QuizAttempt> completed = attemptRepository
                .findByCompanyIdAndUserIdOrderByStartedAtDesc(companyId, userId)
                .stream()
                .filter(a -> a.getStatus() != AttemptStatus.IN_PROGRESS)
                .toList();

        Set<String> quizIds = new HashSet<>();
        for (QuizAttempt a : completed) {
            if (StringUtils.hasText(a.getQuizId())) {
                quizIds.add(a.getQuizId());
            }
        }
        Map<String, Boolean> visibilityMap = quizService.getShowResultsImmediatelyMap(companyId, quizIds);

        return completed.stream()
                .map(a -> {
                    boolean resultsVisible = visibilityMap.getOrDefault(a.getQuizId(), true);
                    return buildSummaryResultDto(a, resultsVisible);
                })
                .toList();
    }

    public QuizAnalyticsDto getQuizAnalytics(Long companyId, String quizId, String teacherUserId) {
        QuizDto quiz = quizService.getOwnedQuizDto(companyId, quizId, teacherUserId);
        List<QuizAttempt> completed = attemptRepository
                .findByCompanyIdAndQuizIdOrderBySubmittedAtDesc(companyId, quizId)
                .stream()
                .filter(a -> a.getStatus() != AttemptStatus.IN_PROGRESS)
                .toList();

        if (completed.isEmpty()) {
            return new QuizAnalyticsDto(quizId, quiz.title(), 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0);
        }

        int total = completed.size();
        int passed = (int) completed.stream().filter(QuizAttempt::isPassed).count();
        double passRate = round2((passed * 100.0) / total);
        double avgPct = round2(completed.stream().mapToDouble(QuizAttempt::getPercentage).average().orElse(0.0));
        double maxPct = completed.stream().mapToDouble(QuizAttempt::getPercentage).max().orElse(0.0);
        double minPct = completed.stream().mapToDouble(QuizAttempt::getPercentage).min().orElse(0.0);
        double avgTime = round2(completed.stream().mapToLong(QuizAttempt::getTimeTakenSeconds).average().orElse(0.0));

        return new QuizAnalyticsDto(quizId, quiz.title(), total, passed, passRate, avgPct, maxPct, minPct, avgTime);
    }

    private QuizAttempt finalizeAttempt(QuizDto quiz, QuizAttempt attempt, AttemptStatus status, LocalDateTime submittedAt) {
        double earned = 0.0;
        int correctCount = 0;
        int wrongCount = 0;
        int unansweredCount = 0;

        for (QuizQuestionDto q : quiz.questions()) {
            Set<String> selected = attempt.getAnswers().getOrDefault(q.questionId(), Set.of());
            if (selected.isEmpty()) {
                unansweredCount++;
            } else if (selected.equals(q.correctOptionIds())) {
                correctCount++;
                earned += q.marks();
            } else {
                wrongCount++;
                if (quiz.negativeMarkingFactor() > 0) {
                    earned -= q.marks() * quiz.negativeMarkingFactor();
                }
            }
        }

        earned = Math.max(0.0, round2(earned));
        int totalMarks = quiz.totalMarks();
        double percentage = totalMarks > 0 ? round2((earned / totalMarks) * 100.0) : 0.0;
        boolean passed = percentage >= quiz.passingPercentage();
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

        QuizAttempt saved = attemptRepository.save(attempt);
        if (saved.isPassed() && quiz.courseId() != null && !quiz.courseId().isBlank()) {
            eventPublisher.publishQuizAttemptPassed(
                    saved.getCompanyId(),
                    saved.getUserId(),
                    quiz.courseId(),
                    saved.getQuizId(),
                    saved.getPercentage());
        }
        return saved;
    }

    private QuizAttemptResultDto buildResultDto(QuizDto quiz, QuizAttempt attempt) {
        if (!quiz.showResultsImmediately()) {
            return buildSummaryResultDto(attempt, false);
        }
        List<QuizAttemptResultDto.QuestionResultDto> breakdown = quiz.questions().stream().map(q -> {
            Set<String> selected = attempt.getAnswers().getOrDefault(q.questionId(), Set.of());
            boolean isCorrect = !selected.isEmpty() && selected.equals(q.correctOptionIds());
            double qEarned = isCorrect
                    ? q.marks()
                    : (!selected.isEmpty() && quiz.negativeMarkingFactor() > 0
                            ? round2(-q.marks() * quiz.negativeMarkingFactor())
                            : 0.0);
            return new QuizAttemptResultDto.QuestionResultDto(
                    q.questionId(),
                    q.prompt(),
                    selected,
                    q.correctOptionIds(),
                    isCorrect,
                    qEarned,
                    q.marks(),
                    q.explanation()
            );
        }).toList();

        return new QuizAttemptResultDto(
                attempt.getAttemptId(),
                attempt.getQuizId(),
                attempt.getQuizTitle(),
                attempt.getUserId(),
                attempt.getUsername(),
                attempt.getAttemptNumber(),
                attempt.getStatus(),
                true,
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

    private QuizAttemptResultDto buildSummaryResultDto(QuizAttempt attempt, boolean resultsVisible) {
        if (!resultsVisible) {
            return new QuizAttemptResultDto(
                    attempt.getAttemptId(),
                    attempt.getQuizId(),
                    attempt.getQuizTitle(),
                    attempt.getUserId(),
                    attempt.getUsername(),
                    attempt.getAttemptNumber(),
                    attempt.getStatus(),
                    false,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    attempt.getTimeTakenSeconds(),
                    attempt.getStartedAt(),
                    attempt.getSubmittedAt(),
                    List.of()
            );
        }
        return new QuizAttemptResultDto(
                attempt.getAttemptId(),
                attempt.getQuizId(),
                attempt.getQuizTitle(),
                attempt.getUserId(),
                attempt.getUsername(),
                attempt.getAttemptNumber(),
                attempt.getStatus(),
                true,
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
                List.of()
        );
    }

    private QuizAttemptStartDto toStartDto(QuizDto quiz, QuizAttempt attempt) {
        Map<String, QuizQuestionDto> byId = new LinkedHashMap<>();
        for (QuizQuestionDto q : quiz.questions()) {
            byId.put(q.questionId(), q);
        }

        List<QuizQuestionDto> orderedQuestions = new ArrayList<>();
        List<String> persistedOrder = attempt.getQuestionOrder();
        if (persistedOrder != null && !persistedOrder.isEmpty()) {
            for (String qId : persistedOrder) {
                QuizQuestionDto q = byId.remove(qId);
                if (q != null) {
                    orderedQuestions.add(q);
                }
            }
        }
        orderedQuestions.addAll(byId.values());

        Map<String, List<String>> optionOrders = attempt.getOptionOrders() != null
                ? attempt.getOptionOrders()
                : Collections.emptyMap();

        List<QuizQuestionDto> sanitized = orderedQuestions.stream().map(q -> {
            List<QuizOptionDto> orderedOpts = orderOptions(q.options(), optionOrders.get(q.questionId()));
            return new QuizQuestionDto(
                    q.questionId(),
                    q.prompt(),
                    q.type(),
                    orderedOpts,
                    Set.of(),
                    q.marks(),
                    null
            );
        }).toList();

        return new QuizAttemptStartDto(
                attempt.getAttemptId(),
                quiz.quizId(),
                quiz.title(),
                attempt.getAttemptNumber(),
                quiz.durationMinutes(),
                quiz.totalMarks(),
                quiz.passingPercentage(),
                attempt.getStartedAt(),
                attempt.getExpiresAt(),
                sanitized,
                attempt.getAnswers()
        );
    }

    private List<QuizOptionDto> orderOptions(List<QuizOptionDto> options, List<String> persistedOptionOrder) {
        if (persistedOptionOrder == null || persistedOptionOrder.isEmpty()) {
            return new ArrayList<>(options);
        }
        Map<String, QuizOptionDto> byId = new LinkedHashMap<>();
        for (QuizOptionDto opt : options) {
            byId.put(opt.optionId(), opt);
        }
        List<QuizOptionDto> ordered = new ArrayList<>(options.size());
        for (String optId : persistedOptionOrder) {
            QuizOptionDto opt = byId.remove(optId);
            if (opt != null) {
                ordered.add(opt);
            }
        }
        ordered.addAll(byId.values());
        return ordered;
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
