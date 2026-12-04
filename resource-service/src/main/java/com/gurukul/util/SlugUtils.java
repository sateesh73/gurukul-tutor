package com.gurukul.util;

import org.springframework.util.StringUtils;

/**
 * Shared slugification helpers for room names, note file names, and identifiers.
 */
public final class SlugUtils {

    private SlugUtils() {
    }

    public static String toSlug(String raw, String fallback) {
        if (!StringUtils.hasText(raw)) {
            return fallback;
        }
        String slug = raw.trim()
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        return slug.isEmpty() ? fallback : slug;
    }
}
