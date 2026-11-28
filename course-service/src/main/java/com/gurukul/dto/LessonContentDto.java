package com.gurukul.dto;

import java.time.LocalDateTime;

public record LessonContentDto(
        String courseId,
        String lessonId,
        String title,
        LessonType type,
        boolean preview,
        String accessUrl,
        LocalDateTime expiresAt
) {
}
