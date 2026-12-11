package com.gurukul.dto;

import java.io.Serializable;
import java.time.Instant;

public record NoteDto(
        String noteId,
        Long companyId,
        String userId,
        String username,
        String fullPath,
        String folderPath,
        String fileName,
        String content,
        String courseId,
        String courseTitle,
        NoteVisibility visibility,
        Instant createdAt,
        Instant updatedAt
) implements Serializable {
}
