package com.gurukul.authservice.events;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EVENTS_EXCHANGE = "gurukul.events";
    public static final String COMPANY_DELETED_ROUTING_KEY = "gurukul.auth.company.deleted";
    public static final String ONBOARDING_REQUESTED_ROUTING_KEY = "gurukul.auth.onboarding.requested";

    @Bean
    TopicExchange gurukulEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }
}
