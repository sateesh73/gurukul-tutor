package com.gurukul.quiz;

import com.gurukul.client.CourseClient;
import com.gurukul.dto.*;
import com.gurukul.exception.BadRequestException;
import com.gurukul.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuizServiceTest {

    @Mock
    private QuizRepository quizRepository;

    @Mock
    private CourseClient courseClient;

    private QuizService quizService;

    @BeforeEach
    void setUp() {
        quizService = new QuizService(quizRepository, courseClient);
    }

    @Test
    void createShouldCalculateTotalMarksAndAssignIds() {
        when(quizRepository.save(any(Quiz.class))).thenAnswer(inv -> {
            Quiz q = inv.getArgument(0);
            q.setQuizId("quiz-1");
            return q;
        });

        UpsertQuizRequest req = new UpsertQuizRequest(
                "course-1",
                "Java Basics",
                "Core Java MCQs",
                "Programming",
                List.of("java"),
                QuizStatus.PUBLISHED,
                30,
                60.0,
                2,
                0.25,
                false,
                false,
                true,
                List.of(
                        new QuizQuestionDto("q1", "2 + 2 = ?", QuestionType.SINGLE_CHOICE,
                                List.of(new QuizOptionDto("o1", "3"), new QuizOptionDto("o2", "4")),
                                Set.of("o2"), 5, "Basic arithmetic"),
                        new QuizQuestionDto("q2", "Select prime numbers", QuestionType.MULTI_SELECT,
                                List.of(new QuizOptionDto("a", "2"), new QuizOptionDto("b", "3"), new QuizOptionDto("c", "4")),
                                Set.of("a", "b"), 10, "2 and 3 are prime")
                )
        );

        QuizDto created = quizService.create(2L, "teacher-1", "ananya", req);
        assertThat(created.quizId()).isEqualTo("quiz-1");
        assertThat(created.totalMarks()).isEqualTo(15);
        assertThat(created.questionCount()).isEqualTo(2);
        assertThat(created.questions().get(0).correctOptionIds()).containsExactly("o2");
    }

    @Test
    void createShouldRejectSingleChoiceWithMultipleCorrectOptions() {
        UpsertQuizRequest req = new UpsertQuizRequest(
                null, "Bad Quiz", null, null, null, QuizStatus.DRAFT,
                15, 50.0, 1, 0.0, false, false, true,
                List.of(new QuizQuestionDto("q1", "Pick one", QuestionType.SINGLE_CHOICE,
                        List.of(new QuizOptionDto("o1", "A"), new QuizOptionDto("o2", "B")),
                        Set.of("o1", "o2"), 5, null))
        );

        assertThatThrownBy(() -> quizService.create(2L, "teacher-1", "ananya", req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("exactly 1 correctOptionId");
    }

    @Test
    void updateShouldDenyDifferentTeacher() {
        Quiz existing = Quiz.builder()
                .quizId("quiz-1")
                .companyId(2L)
                .createdByUserId("teacher-1")
                .status(QuizStatus.DRAFT)
                .questions(List.of())
                .build();
        when(quizRepository.findByQuizIdAndCompanyId("quiz-1", 2L)).thenReturn(Optional.of(existing));

        UpsertQuizRequest req = new UpsertQuizRequest(
                null, "Hijack", null, null, null, QuizStatus.PUBLISHED,
                15, 50.0, 1, 0.0, false, false, true,
                List.of(new QuizQuestionDto("q1", "Q?", QuestionType.SINGLE_CHOICE,
                        List.of(new QuizOptionDto("o1", "A"), new QuizOptionDto("o2", "B")),
                        Set.of("o1"), 5, null))
        );

        assertThatThrownBy(() -> quizService.update(2L, "quiz-1", "teacher-2", req))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void findByIdShouldHideAnswerKeyAndDraftsFromStudents() {
        Quiz draft = Quiz.builder()
                .quizId("quiz-draft")
                .companyId(2L)
                .status(QuizStatus.DRAFT)
                .questions(List.of())
                .build();
        when(quizRepository.findByQuizIdAndCompanyId("quiz-draft", 2L)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> quizService.findById(2L, "quiz-draft", false))
                .isInstanceOf(ResourceNotFoundException.class);

        Quiz published = Quiz.builder()
                .quizId("quiz-pub")
                .companyId(2L)
                .status(QuizStatus.PUBLISHED)
                .questions(List.of(Quiz.QuizQuestion.builder()
                        .questionId("q1")
                        .prompt("Capital of India?")
                        .type(QuestionType.SINGLE_CHOICE)
                        .options(List.of(
                                Quiz.QuizOption.builder().optionId("o1").text("Mumbai").build(),
                                Quiz.QuizOption.builder().optionId("o2").text("New Delhi").build()))
                        .correctOptionIds(Set.of("o2"))
                        .marks(4)
                        .explanation("New Delhi is the capital.")
                        .build()))
                .build();
        when(quizRepository.findByQuizIdAndCompanyId("quiz-pub", 2L)).thenReturn(Optional.of(published));

        QuizDto studentView = quizService.findById(2L, "quiz-pub", false);
        assertThat(studentView.questions().get(0).correctOptionIds()).isEmpty();
        assertThat(studentView.questions().get(0).explanation()).isNull();
    }
}
