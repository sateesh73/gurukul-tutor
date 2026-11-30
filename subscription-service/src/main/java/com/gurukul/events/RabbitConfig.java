package com.gurukul.events;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EVENTS_EXCHANGE = "gurukul.events";
    public static final String EVENTS_DLX = "gurukul.events.dlx";
    public static final String COMPANY_DELETED_QUEUE = "gurukul.subscription.company-deleted";
    public static final String COMPANY_DELETED_DLQ = "gurukul.subscription.company-deleted.dlq";
    public static final String COMPANY_DELETED_ROUTING_KEY = "gurukul.auth.company.deleted";

    @Bean
    TopicExchange gurukulEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    DirectExchange gurukulEventsDlx() {
        return new DirectExchange(EVENTS_DLX, true, false);
    }

    @Bean
    Queue companyDeletedQueue() {
        return QueueBuilder.durable(COMPANY_DELETED_QUEUE)
                .deadLetterExchange(EVENTS_DLX)
                .deadLetterRoutingKey(COMPANY_DELETED_DLQ)
                .build();
    }

    @Bean
    Queue companyDeletedDlq() {
        return QueueBuilder.durable(COMPANY_DELETED_DLQ).build();
    }

    @Bean
    Binding companyDeletedBinding(Queue companyDeletedQueue, TopicExchange gurukulEventsExchange) {
        return BindingBuilder.bind(companyDeletedQueue)
                .to(gurukulEventsExchange)
                .with(COMPANY_DELETED_ROUTING_KEY);
    }

    @Bean
    Binding companyDeletedDlqBinding(Queue companyDeletedDlq, DirectExchange gurukulEventsDlx) {
        return BindingBuilder.bind(companyDeletedDlq)
                .to(gurukulEventsDlx)
                .with(COMPANY_DELETED_DLQ);
    }
}
