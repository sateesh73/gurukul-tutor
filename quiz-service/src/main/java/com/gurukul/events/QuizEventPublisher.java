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
public class QuizEventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public void publishQuizAttemptPassed(
            Long companyId, String userId, String courseId, String quizId, double percentage) {
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "eventId", UUID.randomUUID().toString(),
                    "eventType", "QuizAttemptPassed",
                    "companyId", companyId,
                    "userId", userId,
                    "courseId", courseId,
                    "quizId", quizId,
                    "percentage", percentage,
                    "occurredAt", Instant.now().toString()
            ));
            rabbitTemplate.convertAndSend(
                    RabbitConfig.EVENTS_EXCHANGE,
                    RabbitConfig.QUIZ_PASSED_ROUTING_KEY,
                    payload
            );
            log.info("Published QuizAttemptPassed event for userId={}, quizId={}, courseId={}, percentage={}%",
                    userId, quizId, courseId, percentage);
        } catch (Exception ex) {
            log.warn("Failed to publish QuizAttemptPassed event: {}", ex.getMessage());
        }
    }
}
