package com.gurukul.events;

import com.gurukul.notifications.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

/**
 * Listens for auth-service OnboardingRequested events and creates an in-app notification
 * for Gurukul Platform Admin (companyId=1, username=sateesh).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OnboardingNotificationListener {

    private static final String QUEUE_NAME = "gurukul.resource.onboarding.notifications";
    private static final String ROUTING_KEY = "gurukul.auth.onboarding.requested";

    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    @Bean
    Queue onboardingNotificationQueue() {
        return new Queue(QUEUE_NAME, true);
    }

    @Bean
    Binding onboardingNotificationBinding(Queue onboardingNotificationQueue, TopicExchange gurukulEventsExchange) {
        return BindingBuilder.bind(onboardingNotificationQueue).to(gurukulEventsExchange).with(ROUTING_KEY);
    }

    @RabbitListener(queues = QUEUE_NAME)
    public void onOnboardingRequested(String payload) {
        try {
            Map<String, Object> data = objectMapper.readValue(payload, new TypeReference<>() {});
            String institutionName = String.valueOf(data.getOrDefault("institutionName", "New Institution"));
            String contactEmail = String.valueOf(data.getOrDefault("contactEmail", ""));
            notificationService.notifyUser(
                    1L,
                    "sateesh",
                    "sateesh",
                    "ONBOARDING_REQUEST",
                    "New Onboarding Request: " + institutionName,
                    institutionName + " (" + contactEmail + ") requested platform onboarding.",
                    "/admin/dashboard"
            );
            log.info("Created Gurukul Admin notification for onboarding request: {}", institutionName);
        } catch (Exception ex) {
            log.warn("Failed to process onboarding notification payload: {}", ex.getMessage());
        }
    }
}
