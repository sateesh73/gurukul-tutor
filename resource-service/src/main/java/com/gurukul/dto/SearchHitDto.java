package com.gurukul.dto;

public record SearchHitDto(
        String id,
        String type,
        String title,
        String subtitle,
        String snippet,
        String courseId,
        String courseTitle
) {
}
