package com.gurukul.events;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EVENTS_EXCHANGE = "gurukul.events";
    public static final String RESOURCE_UPSERTED_ROUTING_KEY = "gurukul.resource.upserted";
    public static final String RESOURCE_DELETED_ROUTING_KEY = "gurukul.resource.deleted";

    @Bean
    TopicExchange gurukulEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }
}
