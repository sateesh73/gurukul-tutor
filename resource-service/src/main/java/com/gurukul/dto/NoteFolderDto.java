package com.gurukul.dto;

import java.time.Instant;

public record NoteFolderDto(
        String folderId,
        Long companyId,
        String userId,
        String folderPath,
        String courseId,
        String courseTitle,
        Instant createdAt,
        Instant updatedAt
) {
}
