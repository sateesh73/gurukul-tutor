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
    public static final String COURSE_DELETED_ROUTING_KEY = "gurukul.course.deleted";
    public static final String COMPANY_DELETED_QUEUE = "gurukul.course.company-deleted";
    public static final String COMPANY_DELETED_DLQ = "gurukul.course.company-deleted.dlq";
    public static final String COMPANY_DELETED_ROUTING_KEY = "gurukul.auth.company.deleted";
    public static final String QUIZ_PASSED_QUEUE = "gurukul.course.quiz-passed";
    public static final String QUIZ_PASSED_DLQ = "gurukul.course.quiz-passed.dlq";
    public static final String QUIZ_PASSED_ROUTING_KEY = "gurukul.quiz.attempt.passed";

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
    Queue quizPassedQueue() {
        return QueueBuilder.durable(QUIZ_PASSED_QUEUE)
                .deadLetterExchange(EVENTS_DLX)
                .deadLetterRoutingKey(QUIZ_PASSED_DLQ)
                .build();
    }

    @Bean
    Queue quizPassedDlq() {
        return QueueBuilder.durable(QUIZ_PASSED_DLQ).build();
    }

    @Bean
    Binding quizPassedBinding(Queue quizPassedQueue, TopicExchange gurukulEventsExchange) {
        return BindingBuilder.bind(quizPassedQueue)
                .to(gurukulEventsExchange)
                .with(QUIZ_PASSED_ROUTING_KEY);
    }

    @Bean
    Binding quizPassedDlqBinding(Queue quizPassedDlq, DirectExchange gurukulEventsDlx) {
        return BindingBuilder.bind(quizPassedDlq)
                .to(gurukulEventsDlx)
                .with(QUIZ_PASSED_DLQ);
    }
}
