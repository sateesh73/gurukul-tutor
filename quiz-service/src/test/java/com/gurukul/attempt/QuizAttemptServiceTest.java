package com.gurukul.attempt;

import com.gurukul.client.CourseClient;
import com.gurukul.client.SubscriptionClient;
import com.gurukul.dto.*;
import com.gurukul.events.QuizEventPublisher;
import com.gurukul.exception.BadRequestException;
import com.gurukul.quiz.QuizService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuizAttemptServiceTest {

    @Mock
    private QuizAttemptRepository attemptRepository;

    @Mock
    private QuizService quizService;

    @Mock
    private QuizEventPublisher eventPublisher;

    @Mock
    private CourseClient courseClient;

    @Mock
    private SubscriptionClient subscriptionClient;

    private QuizAttemptService attemptService;

    @BeforeEach
    void setUp() {
        attemptService = new QuizAttemptService(
                attemptRepository, quizService, eventPublisher, courseClient, subscriptionClient);
    }

    private QuizDto sampleQuizDto(boolean shuffleQuestions, boolean shuffleOptions, boolean showResultsImmediately, String courseId) {
        return new QuizDto(
                "quiz-1",
                2L,
                "teacher-1",
                "ananya",
                courseId,
                "Math Exam",
                "Algebra & Arithmetic",
                "Math",
                List.of(),
                QuizStatus.PUBLISHED,
                30,
                60.0,
                2,
                0.25,
                shuffleQuestions,
                shuffleOptions,
                showResultsImmediately,
                10,
                2,
                List.of(
                        new QuizQuestionDto("q1", "2 + 2?", QuestionType.SINGLE_CHOICE,
                                List.of(new QuizOptionDto("o1", "3"), new QuizOptionDto("o2", "4")),
                                Set.of("o2"), 6, "2+2=4"),
                        new QuizQuestionDto("q2", "3 + 3?", QuestionType.SINGLE_CHOICE,
                                List.of(new QuizOptionDto("o3", "5"), new QuizOptionDto("o4", "6")),
                                Set.of("o4"), 4, "3+3=6")
                ),
                LocalDateTime.now(),
                LocalDateTime.now()
        );
    }

    @Test
    void submitAttemptShouldCalculateScoreNegativeMarkingPercentageAndNotPublishEventOnFail() {
        QuizDto quiz = sampleQuizDto(false, false, true, "course-1");
        QuizAttempt inProgress = QuizAttempt.builder()
                .attemptId("att-1")
                .companyId(2L)
                .quizId("quiz-1")
                .quizTitle("Math Exam")
                .userId("student-1")
                .username("aarav")
                .attemptNumber(1)
                .status(AttemptStatus.IN_PROGRESS)
                .answers(new HashMap<>())
                .totalMarks(10)
                .startedAt(LocalDateTime.now().minusMinutes(5))
                .expiresAt(LocalDateTime.now().plusMinutes(25))
                .build();

        when(quizService.getQuizForInternalUse(2L, "quiz-1")).thenReturn(quiz);
        when(attemptRepository.findByAttemptIdAndCompanyId("att-1", 2L)).thenReturn(Optional.of(inProgress));
        when(attemptRepository.save(any(QuizAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        // q1 correct (+6), q2 wrong (-4 * 0.25 = -1) => 5.0 / 10.0 = 50.0% (< 60% passing)
        SaveAnswersRequest req = new SaveAnswersRequest(Map.of(
                "q1", Set.of("o2"),
                "q2", Set.of("o3")
        ));

        QuizAttemptResultDto result = attemptService.submitAttempt(2L, "quiz-1", "att-1", "student-1", req);
        assertThat(result.resultsVisible()).isTrue();
        assertThat(result.earnedMarks()).isEqualTo(5.0);
        assertThat(result.totalMarks()).isEqualTo(10);
        assertThat(result.percentage()).isEqualTo(50.0);
        assertThat(result.passed()).isFalse();
        verify(eventPublisher, never()).publishQuizAttemptPassed(anyLong(), anyString(), anyString(), anyString(), anyDouble());
    }

    @Test
    void submitAttemptShouldPublishQuizAttemptPassedEventWhenPassed() {
        QuizDto quiz = sampleQuizDto(false, false, true, "course-1");
        QuizAttempt inProgress = QuizAttempt.builder()
                .attemptId("att-2")
                .companyId(2L)
                .quizId("quiz-1")
                .quizTitle("Math Exam")
                .userId("student-1")
                .username("aarav")
                .attemptNumber(1)
                .status(AttemptStatus.IN_PROGRESS)
                .answers(new HashMap<>())
                .totalMarks(10)
                .startedAt(LocalDateTime.now().minusMinutes(3))
                .expiresAt(LocalDateTime.now().plusMinutes(27))
                .build();

        when(quizService.getQuizForInternalUse(2L, "quiz-1")).thenReturn(quiz);
        when(attemptRepository.findByAttemptIdAndCompanyId("att-2", 2L)).thenReturn(Optional.of(inProgress));
        when(attemptRepository.save(any(QuizAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        SaveAnswersRequest req = new SaveAnswersRequest(Map.of(
                "q1", Set.of("o2"),
                "q2", Set.of("o4")
        ));

        QuizAttemptResultDto result = attemptService.submitAttempt(2L, "quiz-1", "att-2", "student-1", req);
        assertThat(result.resultsVisible()).isTrue();
        assertThat(result.passed()).isTrue();
        assertThat(result.percentage()).isEqualTo(100.0);
        verify(eventPublisher).publishQuizAttemptPassed(2L, "student-1", "course-1", "quiz-1", 100.0);
    }

    @Test
    void startAttemptShouldEnforceMaxAttemptsAndSubscriptionForCourseQuizzes() {
        QuizDto quiz = sampleQuizDto(false, false, true, "course-1");
        when(quizService.getQuizForInternalUse(2L, "quiz-1")).thenReturn(quiz);
        when(courseClient.getCourseSummary("course-1"))
                .thenReturn(new CourseClient.CourseSummary("course-1", 2L, "PUBLISHED", BigDecimal.TEN, "GOLD"));
        when(attemptRepository.findFirstByCompanyIdAndQuizIdAndUserIdAndStatusOrderByStartedAtDesc(
                2L, "quiz-1", "student-1", AttemptStatus.IN_PROGRESS))
                .thenReturn(Optional.empty());
        when(attemptRepository.countByCompanyIdAndQuizIdAndUserIdAndStatusIn(
                2L, "quiz-1", "student-1", List.of(AttemptStatus.SUBMITTED, AttemptStatus.TIMED_OUT)))
                .thenReturn(2L);

        assertThatThrownBy(() -> attemptService.startOrResumeAttempt(2L, "quiz-1", "student-1", "aarav", false))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Maximum attempts");
        verify(subscriptionClient).requireStudentCourseAccess("course-1", "GOLD");

        // Staff skips subscription check and can start attempt
        when(attemptRepository.save(any(QuizAttempt.class))).thenAnswer(inv -> inv.getArgument(0));
        QuizAttemptStartDto staffStart = attemptService.startOrResumeAttempt(2L, "quiz-1", "teacher-1", "ananya", true);
        assertThat(staffStart.quizId()).isEqualTo("quiz-1");
        verify(subscriptionClient, times(1)).requireStudentCourseAccess("course-1", "GOLD");
    }

    @Test
    void startSaveAndResumeShouldPersistQuestionAndOptionOrdersWithoutReshuffling() {
        QuizDto quiz = sampleQuizDto(true, true, true, null);
        when(quizService.getQuizForInternalUse(2L, "quiz-1")).thenReturn(quiz);

        List<QuizAttempt> store = new ArrayList<>();
        when(attemptRepository.findFirstByCompanyIdAndQuizIdAndUserIdAndStatusOrderByStartedAtDesc(
                2L, "quiz-1", "student-1", AttemptStatus.IN_PROGRESS))
                .thenAnswer(inv -> store.stream().findFirst());
        when(attemptRepository.countByCompanyIdAndQuizIdAndUserIdAndStatusIn(
                2L, "quiz-1", "student-1", List.of(AttemptStatus.SUBMITTED, AttemptStatus.TIMED_OUT)))
                .thenReturn(0L);
        when(attemptRepository.save(any(QuizAttempt.class))).thenAnswer(inv -> {
            QuizAttempt a = inv.getArgument(0);
            if (a.getAttemptId() == null) {
                a.setAttemptId("att-shuffled");
            }
            store.clear();
            store.add(a);
            return a;
        });
        when(attemptRepository.findByAttemptIdAndCompanyId("att-shuffled", 2L))
                .thenAnswer(inv -> store.stream().findFirst());

        QuizAttemptStartDto started = attemptService.startOrResumeAttempt(2L, "quiz-1", "student-1", "aarav", false);
        List<String> initialQOrder = started.questions().stream().map(QuizQuestionDto::questionId).toList();
        Map<String, List<String>> initialOptOrders = new HashMap<>();
        started.questions().forEach(q -> initialOptOrders.put(q.questionId(),
                q.options().stream().map(QuizOptionDto::optionId).toList()));

        // Verify persisted on QuizAttempt
        assertThat(store.getFirst().getQuestionOrder()).isEqualTo(initialQOrder);
        assertThat(store.getFirst().getOptionOrders()).isEqualTo(initialOptOrders);

        // Save answers & resume multiple times -> order must remain identical
        for (int i = 0; i < 5; i++) {
            QuizAttemptStartDto saved = attemptService.saveAnswers(
                    2L, "quiz-1", "att-shuffled", "student-1",
                    new SaveAnswersRequest(Map.of("q1", Set.of("o2"))));
            assertThat(saved.questions().stream().map(QuizQuestionDto::questionId).toList())
                    .isEqualTo(initialQOrder);
            saved.questions().forEach(q -> assertThat(q.options().stream().map(QuizOptionDto::optionId).toList())
                    .isEqualTo(initialOptOrders.get(q.questionId())));

            QuizAttemptStartDto resumed = attemptService.startOrResumeAttempt(2L, "quiz-1", "student-1", "aarav", false);
            assertThat(resumed.questions().stream().map(QuizQuestionDto::questionId).toList())
                    .isEqualTo(initialQOrder);
        }
    }

    @Test
    void hiddenResultsShouldMaskScoresAcrossSubmitGetMyQuizAttemptsAndGetAllMyAttempts() {
        QuizDto hiddenQuiz = sampleQuizDto(false, false, false, null);
        QuizAttempt inProgress = QuizAttempt.builder()
                .attemptId("att-hidden")
                .companyId(2L)
                .quizId("quiz-1")
                .quizTitle("Math Exam")
                .userId("student-1")
                .username("aarav")
                .attemptNumber(1)
                .status(AttemptStatus.IN_PROGRESS)
                .answers(new HashMap<>())
                .totalMarks(10)
                .startedAt(LocalDateTime.now().minusMinutes(2))
                .expiresAt(LocalDateTime.now().plusMinutes(28))
                .build();

        when(quizService.getQuizForInternalUse(2L, "quiz-1")).thenReturn(hiddenQuiz);
        when(attemptRepository.findByAttemptIdAndCompanyId("att-hidden", 2L)).thenReturn(Optional.of(inProgress));
        when(attemptRepository.save(any(QuizAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        QuizAttemptResultDto submitted = attemptService.submitAttempt(
                2L, "quiz-1", "att-hidden", "student-1",
                new SaveAnswersRequest(Map.of("q1", Set.of("o2"), "q2", Set.of("o4"))));

        assertThat(submitted.resultsVisible()).isFalse();
        assertThat(submitted.earnedMarks()).isNull();
        assertThat(submitted.totalMarks()).isNull();
        assertThat(submitted.percentage()).isNull();
        assertThat(submitted.passed()).isNull();
        assertThat(submitted.correctCount()).isNull();
        assertThat(submitted.wrongCount()).isNull();
        assertThat(submitted.unansweredCount()).isNull();
        assertThat(submitted.questionResults()).isEmpty();

        // Persisted attempt still holds real computed values internally
        assertThat(inProgress.getEarnedMarks()).isEqualTo(10.0);
        assertThat(inProgress.isPassed()).isTrue();

        when(attemptRepository.findByCompanyIdAndQuizIdAndUserIdOrderByAttemptNumberDesc(2L, "quiz-1", "student-1"))
                .thenReturn(List.of(inProgress));
        List<QuizAttemptResultDto> perQuiz = attemptService.getMyQuizAttempts(2L, "quiz-1", "student-1");
        assertThat(perQuiz).hasSize(1);
        assertThat(perQuiz.getFirst().resultsVisible()).isFalse();
        assertThat(perQuiz.getFirst().earnedMarks()).isNull();
        assertThat(perQuiz.getFirst().percentage()).isNull();

        when(attemptRepository.findByCompanyIdAndUserIdOrderByStartedAtDesc(2L, "student-1"))
                .thenReturn(List.of(inProgress));
        when(quizService.getShowResultsImmediatelyMap(eq(2L), anyCollection()))
                .thenReturn(Map.of("quiz-1", false));

        List<QuizAttemptResultDto> allMine = attemptService.getAllMyAttempts(2L, "student-1");
        assertThat(allMine).hasSize(1);
        assertThat(allMine.getFirst().resultsVisible()).isFalse();
        assertThat(allMine.getFirst().earnedMarks()).isNull();
        assertThat(allMine.getFirst().passed()).isNull();
    }
}
