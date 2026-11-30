package com.gurukul.events;

import com.gurukul.course.CourseService;
import com.gurukul.progress.ProgressService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseEventListenerTest {

    @Mock
    private CourseService courseService;

    @Mock
    private ProgressService progressService;

    @Test
    void onCompanyDeletedShouldArchiveCompanyCourses() {
        when(courseService.archiveAllByCompany(2L)).thenReturn(3);

        CourseEventListener listener = new CourseEventListener(courseService, progressService, new ObjectMapper());
        listener.onCompanyDeleted("{\"eventType\":\"CompanyDeleted\",\"companyId\":2}");

        verify(courseService).archiveAllByCompany(2L);
    }

    @Test
    void onQuizAttemptPassedShouldRecordQuizPassedOnProgress() {
        CourseEventListener listener = new CourseEventListener(courseService, progressService, new ObjectMapper());
        listener.onQuizAttemptPassed("""
                {
                  "eventType": "QuizAttemptPassed",
                  "companyId": 1,
                  "userId": "stu-1",
                  "courseId": "course-99",
                  "quizId": "quiz-77",
                  "percentage": 92.5
                }
                """);

        verify(progressService).recordQuizPassed("stu-1", 1L, "course-99", "quiz-77");
    }

    @Test
    void onQuizAttemptPassedShouldRejectMalformedJsonAndPropagateServiceErrors() {
        CourseEventListener listener = new CourseEventListener(courseService, progressService, new ObjectMapper());

        assertThatThrownBy(() -> listener.onQuizAttemptPassed("{not-valid-json"))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        assertThatThrownBy(() -> listener.onCompanyDeleted("{not-valid-json"))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        doThrow(new IllegalStateException("DB down"))
                .when(progressService).recordQuizPassed("stu-1", 1L, "c1", "q1");

        assertThatThrownBy(() -> listener.onQuizAttemptPassed(
                "{\"companyId\":1,\"userId\":\"stu-1\",\"courseId\":\"c1\",\"quizId\":\"q1\",\"percentage\":85.0}"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DB down");
    }
}
