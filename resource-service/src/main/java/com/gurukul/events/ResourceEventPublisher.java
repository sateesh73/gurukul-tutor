package com.gurukul.events;

import com.gurukul.dto.ResourceToolDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class ResourceEventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public void publishResourceUpserted(ResourceToolDto tool) {
        if (!tool.sellable()) {
            return;
        }
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "resourceId", tool.resourceId(),
                    "companyId", tool.companyId(),
                    "productCode", tool.productCode(),
                    "title", tool.title(),
                    "description", tool.description() != null ? tool.description() : "",
                    "toolType", tool.toolType().name(),
                    "subscriptionPackage", tool.subscriptionPackage().name(),
                    "price", tool.price(),
                    "sellable", tool.sellable()
            ));
            rabbitTemplate.convertAndSend(
                    RabbitConfig.EVENTS_EXCHANGE,
                    RabbitConfig.RESOURCE_UPSERTED_ROUTING_KEY,
                    payload
            );
            log.info("Published ResourceUpserted event: resourceId={}, productCode={}, package={}",
                    tool.resourceId(), tool.productCode(), tool.subscriptionPackage());
        } catch (AmqpException ex) {
            log.warn("Failed to publish ResourceUpserted event for resourceId={}: {}", tool.resourceId(), ex.getMessage());
        }
    }

    public void publishResourceDeleted(String resourceId, Long companyId, String productCode) {
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "resourceId", resourceId,
                    "companyId", companyId,
                    "productCode", productCode
            ));
            rabbitTemplate.convertAndSend(
                    RabbitConfig.EVENTS_EXCHANGE,
                    RabbitConfig.RESOURCE_DELETED_ROUTING_KEY,
                    payload
            );
        } catch (AmqpException ex) {
            log.warn("Failed to publish ResourceDeleted event for resourceId={}: {}", resourceId, ex.getMessage());
        }
    }
}
