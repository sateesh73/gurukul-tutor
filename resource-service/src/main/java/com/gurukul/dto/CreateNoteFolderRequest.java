package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateNoteFolderRequest(
        @NotBlank(message = "Folder path is required")
        String folderPath,
        String courseId,
        String courseTitle
) {
}
