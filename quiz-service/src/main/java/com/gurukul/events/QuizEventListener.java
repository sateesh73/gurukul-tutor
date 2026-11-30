package com.gurukul.events;

import com.gurukul.quiz.QuizService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Consumes domain events in quiz-service (CompanyDeleted & CourseDeleted -> archive quizzes).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QuizEventListener {

    private final QuizService quizService;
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
        int archived = quizService.archiveByCompany(companyId);
        log.info("Processed CompanyDeleted companyId={}: archived {} quizzes", companyId, archived);
    }

    @RabbitListener(queues = RabbitConfig.COURSE_DELETED_QUEUE)
    public void onCourseDeleted(String payload) {
        JsonNode node;
        try {
            node = objectMapper.readTree(payload);
        } catch (JacksonException ex) {
            throw new AmqpRejectAndDontRequeueException("Malformed CourseDeleted JSON payload", ex);
        }
        if (!node.hasNonNull("companyId") || !node.hasNonNull("courseId")) {
            throw new AmqpRejectAndDontRequeueException("Missing companyId or courseId in CourseDeleted payload");
        }
        Long companyId = node.get("companyId").asLong();
        String courseId = node.get("courseId").asText();
        int archived = quizService.archiveByCompanyAndCourse(companyId, courseId);
        log.info("Processed CourseDeleted courseId={}: archived {} quizzes", courseId, archived);
    }
}
