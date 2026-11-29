package com.gurukul.attempt;

import com.gurukul.dto.*;
import com.gurukul.exception.BadRequestException;
import com.gurukul.quiz.Quiz;
import com.gurukul.quiz.QuizService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuizAttemptServiceTest {

    @Mock
    private QuizAttemptRepository attemptRepository;

    @Mock
    private QuizService quizService;

    private QuizAttemptService attemptService;

    @BeforeEach
    void setUp() {
        attemptService = new QuizAttemptService(attemptRepository, quizService);
    }

    private Quiz sampleQuiz() {
        return Quiz.builder()
                .quizId("quiz-1")
                .companyId(2L)
                .createdByUserId("teacher-1")
                .title("Math Exam")
                .status(QuizStatus.PUBLISHED)
                .durationMinutes(30)
                .passingPercentage(60.0)
                .maxAttempts(2)
                .negativeMarkingFactor(0.25)
                .showResultsImmediately(true)
                .totalMarks(10)
                .questionCount(2)
                .questions(List.of(
                        Quiz.QuizQuestion.builder()
                                .questionId("q1")
                                .prompt("2 + 2?")
                                .type(QuestionType.SINGLE_CHOICE)
                                .options(List.of(
                                        Quiz.QuizOption.builder().optionId("o1").text("3").build(),
                                        Quiz.QuizOption.builder().optionId("o2").text("4").build()))
                                .correctOptionIds(Set.of("o2"))
                                .marks(6)
                                .explanation("2+2=4")
                                .build(),
                        Quiz.QuizQuestion.builder()
                                .questionId("q2")
                                .prompt("3 + 3?")
                                .type(QuestionType.SINGLE_CHOICE)
                                .options(List.of(
                                        Quiz.QuizOption.builder().optionId("o3").text("5").build(),
                                        Quiz.QuizOption.builder().optionId("o4").text("6").build()))
                                .correctOptionIds(Set.of("o4"))
                                .marks(4)
                                .explanation("3+3=6")
                                .build()
                ))
                .build();
    }

    @Test
    void submitAttemptShouldCalculateScoreNegativeMarkingAndPercentage() {
        Quiz quiz = sampleQuiz();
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

        when(quizService.getQuizEntity(2L, "quiz-1")).thenReturn(quiz);
        when(attemptRepository.findByAttemptIdAndCompanyId("att-1", 2L)).thenReturn(Optional.of(inProgress));
        when(attemptRepository.save(any(QuizAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        // q1 correct (+6), q2 wrong (-4 * 0.25 = -1) => 5.0 / 10.0 = 50.0% (< 60% passing)
        SaveAnswersRequest req = new SaveAnswersRequest(Map.of(
                "q1", Set.of("o2"),
                "q2", Set.of("o3")
        ));

        QuizAttemptResultDto result = attemptService.submitAttempt(2L, "quiz-1", "att-1", "student-1", req);
        assertThat(result.earnedMarks()).isEqualTo(5.0);
        assertThat(result.totalMarks()).isEqualTo(10);
        assertThat(result.percentage()).isEqualTo(50.0);
        assertThat(result.passed()).isFalse();
        assertThat(result.correctCount()).isEqualTo(1);
        assertThat(result.wrongCount()).isEqualTo(1);
        assertThat(result.unansweredCount()).isEqualTo(0);
        assertThat(result.questionResults()).hasSize(2);
    }

    @Test
    void startAttemptShouldEnforceMaxAttempts() {
        Quiz quiz = sampleQuiz();
        when(quizService.getQuizEntity(2L, "quiz-1")).thenReturn(quiz);
        when(attemptRepository.findFirstByCompanyIdAndQuizIdAndUserIdAndStatusOrderByStartedAtDesc(
                2L, "quiz-1", "student-1", AttemptStatus.IN_PROGRESS))
                .thenReturn(Optional.empty());
        when(attemptRepository.countByCompanyIdAndQuizIdAndUserIdAndStatusIn(
                2L, "quiz-1", "student-1", List.of(AttemptStatus.SUBMITTED, AttemptStatus.TIMED_OUT)))
                .thenReturn(2L);

        assertThatThrownBy(() -> attemptService.startOrResumeAttempt(2L, "quiz-1", "student-1", "aarav"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Maximum attempts");
    }
}
