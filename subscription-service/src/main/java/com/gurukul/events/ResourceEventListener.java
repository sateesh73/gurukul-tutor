package com.gurukul.events;

import com.gurukul.product.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Argument;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

@Slf4j
@Component
@RequiredArgsConstructor
public class ResourceEventListener {

    private final ProductService productService;
    private final ObjectMapper objectMapper;

    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(
                    value = RabbitConfig.RESOURCE_UPSERTED_QUEUE,
                    durable = "true",
                    arguments = {
                            @Argument(name = "x-dead-letter-exchange", value = RabbitConfig.EVENTS_DLX),
                            @Argument(name = "x-dead-letter-routing-key", value = RabbitConfig.RESOURCE_UPSERTED_DLQ)
                    }
            ),
            exchange = @Exchange(value = RabbitConfig.EVENTS_EXCHANGE, type = ExchangeTypes.TOPIC, durable = "true"),
            key = RabbitConfig.RESOURCE_UPSERTED_ROUTING_KEY
    ))
    public void onResourceUpserted(String payload) {
        JsonNode node;
        try {
            node = objectMapper.readTree(payload);
        } catch (JacksonException ex) {
            throw new AmqpRejectAndDontRequeueException("Malformed ResourceUpserted JSON payload", ex);
        }
        if (!node.hasNonNull("productCode") || !node.hasNonNull("title")) {
            throw new AmqpRejectAndDontRequeueException("Missing productCode/title in ResourceUpserted payload");
        }
        String productCode = node.get("productCode").asText();
        String title = node.get("title").asText();
        String description = node.hasNonNull("description") ? node.get("description").asText() : "";
        BigDecimal price = node.hasNonNull("price")
                ? new BigDecimal(node.get("price").asText())
                : BigDecimal.ZERO;
        boolean sellable = !node.has("sellable") || node.get("sellable").asBoolean(true);

        productService.upsertFromResource(productCode, title, description, price, sellable);
    }
}
