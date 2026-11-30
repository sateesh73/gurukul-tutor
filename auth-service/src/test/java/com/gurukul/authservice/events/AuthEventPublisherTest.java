package com.gurukul.authservice.events;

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
class AuthEventPublisherTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    void publishCompanyDeletedShouldSendJsonToEventsExchange() {
        AuthEventPublisher publisher = new AuthEventPublisher(rabbitTemplate, new ObjectMapper());
        publisher.publishCompanyDeleted(42L);

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(rabbitTemplate).convertAndSend(
                eq(RabbitConfig.EVENTS_EXCHANGE),
                eq(RabbitConfig.COMPANY_DELETED_ROUTING_KEY),
                captor.capture());

        assertThat(captor.getValue()).contains("\"eventType\":\"CompanyDeleted\"");
        assertThat(captor.getValue()).contains("\"companyId\":42");
    }
}
