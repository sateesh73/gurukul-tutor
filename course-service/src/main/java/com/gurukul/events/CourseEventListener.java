package com.gurukul.events;

import com.gurukul.course.CourseService;
import com.gurukul.progress.ProgressService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Consumes domain events in course-service (CompanyDeleted -> archive company courses,
 * QuizAttemptPassed -> record passed quiz milestone in EnrollmentProgress).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CourseEventListener {

    private final CourseService courseService;
    private final ProgressService progressService;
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
        int archived = courseService.archiveAllByCompany(companyId);
        log.info("Processed CompanyDeleted event for companyId={}: archived {} courses", companyId, archived);
    }

    @RabbitListener(queues = RabbitConfig.QUIZ_PASSED_QUEUE)
    public void onQuizAttemptPassed(String payload) {
        JsonNode node;
        try {
            node = objectMapper.readTree(payload);
        } catch (JacksonException ex) {
            throw new AmqpRejectAndDontRequeueException("Malformed QuizAttemptPassed JSON payload", ex);
        }

        String courseId = node.path("courseId").asText("");
        if (!StringUtils.hasText(courseId)) {
            log.debug("Ignoring QuizAttemptPassed without courseId");
            return;
        }
        if (!node.hasNonNull("companyId") || !node.hasNonNull("userId") || !node.hasNonNull("quizId")) {
            throw new AmqpRejectAndDontRequeueException("Missing required fields in QuizAttemptPassed payload");
        }

        Long companyId = node.get("companyId").asLong();
        String userId = node.get("userId").asText();
        String quizId = node.get("quizId").asText();
        double percentage = node.path("percentage").asDouble(0.0);

        progressService.recordQuizPassed(userId, companyId, courseId, quizId);
        log.info("Recorded QuizAttemptPassed event: userId={}, companyId={}, courseId={}, quizId={}, percentage={}%",
                userId, companyId, courseId, quizId, percentage);
    }
}
