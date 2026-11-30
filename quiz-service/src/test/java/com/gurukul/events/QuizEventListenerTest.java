package com.gurukul.events;

import com.gurukul.quiz.QuizService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuizEventListenerTest {

    @Mock
    private QuizService quizService;

    @Test
    void onCourseDeletedShouldArchiveLinkedQuizzes() {
        when(quizService.archiveByCompanyAndCourse(2L, "c1")).thenReturn(2);

        QuizEventListener listener = new QuizEventListener(quizService, new ObjectMapper());
        listener.onCourseDeleted("{\"eventType\":\"CourseDeleted\",\"companyId\":2,\"courseId\":\"c1\"}");

        verify(quizService).archiveByCompanyAndCourse(2L, "c1");
    }

    @Test
    void onCompanyDeletedShouldArchiveCompanyQuizzes() {
        when(quizService.archiveByCompany(2L)).thenReturn(5);

        QuizEventListener listener = new QuizEventListener(quizService, new ObjectMapper());
        listener.onCompanyDeleted("{\"eventType\":\"CompanyDeleted\",\"companyId\":2}");

        verify(quizService).archiveByCompany(2L);
    }

    @Test
    void shouldRejectMalformedJsonAndPropagateServiceErrors() {
        QuizEventListener listener = new QuizEventListener(quizService, new ObjectMapper());

        assertThatThrownBy(() -> listener.onCompanyDeleted("{bad-json"))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> listener.onCourseDeleted("{bad-json"))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> listener.onCourseDeleted("{\"companyId\":2}"))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        when(quizService.archiveByCompany(8L)).thenThrow(new IllegalStateException("Mongo down"));
        assertThatThrownBy(() -> listener.onCompanyDeleted("{\"companyId\":8}"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Mongo down");
    }
}
