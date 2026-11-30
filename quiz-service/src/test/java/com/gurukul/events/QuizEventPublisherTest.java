package com.gurukul.events;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class QuizEventPublisherTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    void publishQuizAttemptPassedShouldSendJsonToEventsExchange() {
        QuizEventPublisher publisher = new QuizEventPublisher(rabbitTemplate, new ObjectMapper());
        publisher.publishQuizAttemptPassed(2L, "stu-1", "course-1", "quiz-1", 92.5);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(rabbitTemplate).convertAndSend(
                eq(RabbitConfig.EVENTS_EXCHANGE),
                eq(RabbitConfig.QUIZ_PASSED_ROUTING_KEY),
                captor.capture());

        assertThat(captor.getValue()).contains("\"eventType\":\"QuizAttemptPassed\"");
        assertThat(captor.getValue()).contains("\"companyId\":2");
        assertThat(captor.getValue()).contains("\"courseId\":\"course-1\"");
        assertThat(captor.getValue()).contains("\"percentage\":92.5");
    }
}
