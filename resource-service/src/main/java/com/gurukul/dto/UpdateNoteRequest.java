package com.gurukul.dto;

public record UpdateNoteRequest(
        String fullPath,
        String folderPath,
        String fileName,
        String content,
        NoteVisibility visibility
) {
}
