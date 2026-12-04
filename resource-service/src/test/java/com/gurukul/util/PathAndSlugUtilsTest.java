package com.gurukul.util;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class PathAndSlugUtilsTest {

    @Test
    void normalizesPathsAndAppendsMarkdownExtension() {
        var resolved = PathValidationUtils.resolveNotePath(null, "/online//java/", "springboot", null);
        assertEquals("online/java", resolved.folderPath());
        assertEquals("springboot.md", resolved.fileName());
        assertEquals("online/java/springboot.md", resolved.fullPath());
    }

    @Test
    void rejectsPathTraversalSegments() {
        assertThrows(ResponseStatusException.class,
                () -> PathValidationUtils.normalizeFolderPath("online/../secret"));
    }

    @Test
    void generatesCleanSlugsWithFallback() {
        assertEquals("spring-boot-101", SlugUtils.toSlug("  Spring Boot 101! ", "fallback"));
        assertEquals("fallback", SlugUtils.toSlug("   ", "fallback"));
    }
}
