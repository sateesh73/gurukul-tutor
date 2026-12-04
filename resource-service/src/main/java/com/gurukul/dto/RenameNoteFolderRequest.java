package com.gurukul.dto;

import jakarta.validation.constraints.NotBlank;

public record RenameNoteFolderRequest(
        @NotBlank(message = "Old folder path is required")
        String oldPath,
        @NotBlank(message = "New folder path is required")
        String newPath
) {
}
