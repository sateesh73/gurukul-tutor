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
class CourseEventPublisherTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    void publishCourseDeletedShouldSendJsonToEventsExchange() {
        CourseEventPublisher publisher = new CourseEventPublisher(rabbitTemplate, new ObjectMapper());
        publisher.publishCourseDeleted(2L, "course-99");

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(rabbitTemplate).convertAndSend(
                eq(RabbitConfig.EVENTS_EXCHANGE),
                eq(RabbitConfig.COURSE_DELETED_ROUTING_KEY),
                captor.capture());

        assertThat(captor.getValue()).contains("\"eventType\":\"CourseDeleted\"");
        assertThat(captor.getValue()).contains("\"companyId\":2");
        assertThat(captor.getValue()).contains("\"courseId\":\"course-99\"");
    }
}
