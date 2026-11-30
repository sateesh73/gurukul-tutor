package com.gurukul.authservice.events;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Publishes domain events from auth-service to RabbitMQ topic exchange 'gurukul.events'.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthEventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public void publishCompanyDeleted(Long companyId) {
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "eventId", UUID.randomUUID().toString(),
                    "eventType", "CompanyDeleted",
                    "companyId", companyId,
                    "occurredAt", Instant.now().toString()
            ));
            rabbitTemplate.convertAndSend(
                    RabbitConfig.EVENTS_EXCHANGE,
                    RabbitConfig.COMPANY_DELETED_ROUTING_KEY,
                    payload
            );
            log.info("Published CompanyDeleted event for companyId={}", companyId);
        } catch (Exception ex) {
            log.warn("Failed to publish CompanyDeleted event for companyId={}: {}", companyId, ex.getMessage());
        }
    }
}
