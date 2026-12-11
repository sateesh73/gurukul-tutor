package com.gurukul.dto;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Set;

public record EnrollmentProgressDto(
        String progressId,
        String userId,
        Long companyId,
        String courseId,
        Set<String> completedLessonIds,
        Set<String> passedQuizIds,
        int totalLessons,
        double progressPercent,
        boolean completed,
        String certificateId,
        LocalDateTime lastAccessedAt,
        LocalDateTime completedAt
) implements Serializable {
}
