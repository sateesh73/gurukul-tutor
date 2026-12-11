package com.gurukul.dto;

import java.io.Serializable;
import java.time.Instant;

public record CourseMaterialDto(
        String materialId,
        Long companyId,
        String courseId,
        String courseTitle,
        String title,
        String description,
        String fileName,
        String contentType,
        long fileSize,
        String uploadedByUserId,
        String uploadedByUsername,
        Instant createdAt
) implements Serializable {
}
