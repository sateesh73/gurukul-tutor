package com.gurukul.dto;

public record CreateNoteRequest(
        String fullPath,
        String folderPath,
        String fileName,
        String content,
        String courseId,
        String courseTitle,
        NoteVisibility visibility
) {
}
