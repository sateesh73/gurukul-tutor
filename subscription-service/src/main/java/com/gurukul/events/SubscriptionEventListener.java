package com.gurukul.events;

import com.gurukul.subscription.SubscriptionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Consumes domain events in subscription-service (e.g. CompanyDeleted -> cancel company & student subscriptions).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SubscriptionEventListener {

    private final SubscriptionService subscriptionService;
    private final ObjectMapper objectMapper;

    @RabbitListener(queues = RabbitConfig.COMPANY_DELETED_QUEUE)
    public void onCompanyDeleted(String payload) {
        JsonNode node;
        try {
            node = objectMapper.readTree(payload);
        } catch (JacksonException ex) {
            throw new AmqpRejectAndDontRequeueException("Malformed CompanyDeleted JSON payload", ex);
        }
        if (!node.hasNonNull("companyId")) {
            throw new AmqpRejectAndDontRequeueException("Missing companyId in CompanyDeleted payload");
        }
        Long companyId = node.get("companyId").asLong();
        int cancelled = subscriptionService.cancelAllByCompany(companyId);
        log.info("Processed CompanyDeleted event for companyId={}: cancelled {} active subscriptions",
                companyId, cancelled);
    }
}
