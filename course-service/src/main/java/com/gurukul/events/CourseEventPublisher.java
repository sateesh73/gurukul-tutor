package com.gurukul.events;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class CourseEventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public void publishCourseDeleted(Long companyId, String courseId) {
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "eventId", UUID.randomUUID().toString(),
                    "eventType", "CourseDeleted",
                    "companyId", companyId,
                    "courseId", courseId,
                    "occurredAt", Instant.now().toString()
            ));
            rabbitTemplate.convertAndSend(
                    RabbitConfig.EVENTS_EXCHANGE,
                    RabbitConfig.COURSE_DELETED_ROUTING_KEY,
                    payload
            );
            log.info("Published CourseDeleted event for companyId={}, courseId={}", companyId, courseId);
        } catch (Exception ex) {
            log.warn("Failed to publish CourseDeleted event: {}", ex.getMessage());
        }
    }
}
