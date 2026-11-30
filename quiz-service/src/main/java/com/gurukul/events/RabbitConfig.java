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
    public static final String QUIZ_PASSED_ROUTING_KEY = "gurukul.quiz.attempt.passed";
    public static final String COMPANY_DELETED_QUEUE = "gurukul.quiz.company-deleted";
    public static final String COMPANY_DELETED_DLQ = "gurukul.quiz.company-deleted.dlq";
    public static final String COMPANY_DELETED_ROUTING_KEY = "gurukul.auth.company.deleted";
    public static final String COURSE_DELETED_QUEUE = "gurukul.quiz.course-deleted";
    public static final String COURSE_DELETED_DLQ = "gurukul.quiz.course-deleted.dlq";
    public static final String COURSE_DELETED_ROUTING_KEY = "gurukul.course.deleted";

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

    @Bean
    Queue courseDeletedQueue() {
        return QueueBuilder.durable(COURSE_DELETED_QUEUE)
                .deadLetterExchange(EVENTS_DLX)
                .deadLetterRoutingKey(COURSE_DELETED_DLQ)
                .build();
    }

    @Bean
    Queue courseDeletedDlq() {
        return QueueBuilder.durable(COURSE_DELETED_DLQ).build();
    }

    @Bean
    Binding courseDeletedBinding(Queue courseDeletedQueue, TopicExchange gurukulEventsExchange) {
        return BindingBuilder.bind(courseDeletedQueue)
                .to(gurukulEventsExchange)
                .with(COURSE_DELETED_ROUTING_KEY);
    }

    @Bean
    Binding courseDeletedDlqBinding(Queue courseDeletedDlq, DirectExchange gurukulEventsDlx) {
        return BindingBuilder.bind(courseDeletedDlq)
                .to(gurukulEventsDlx)
                .with(COURSE_DELETED_DLQ);
    }
}
