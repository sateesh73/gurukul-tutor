package com.gurukul.course;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("LessonStorageService Unit Tests")
class LessonStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Should store valid video file and reject empty, path-traversal, or unsupported files")
    void shouldStoreAndValidateVideos() {
        LessonStorageService storage = new LessonStorageService(tempDir.toString());

        MockMultipartFile validMp4 = new MockMultipartFile(
                "file", "lecture-1.mp4", "video/mp4", "fake-video-bytes".getBytes());
        var stored = storage.storeVideo(1L, "course-1", "les-1", validMp4);
        assertThat(stored.videoUrl()).startsWith("/media/1/course-1/les-1/");
        assertThat(stored.contentType()).isEqualTo("video/mp4");
        assertThat(stored.fileSizeBytes()).isEqualTo(16L);
        assertThat(Files.exists(tempDir.resolve("1/course-1/les-1"))).isTrue();

        // Empty file
        MockMultipartFile empty = new MockMultipartFile("file", "empty.mp4", "video/mp4", new byte[0]);
        assertThatThrownBy(() -> storage.storeVideo(1L, "c", "l", empty))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.storeVideo(1L, "c", "l", null))
                .isInstanceOf(IllegalArgumentException.class);

        // Path traversal
        MockMultipartFile traversal = new MockMultipartFile("file", "../evil.mp4", "video/mp4", "x".getBytes());
        assertThatThrownBy(() -> storage.storeVideo(1L, "c", "l", traversal))
                .isInstanceOf(IllegalArgumentException.class);

        // Unsupported format
        MockMultipartFile exe = new MockMultipartFile("file", "malware.exe", "application/octet-stream", "x".getBytes());
        assertThatThrownBy(() -> storage.storeVideo(1L, "c", "l", exe))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
