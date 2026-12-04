package com.gurukul.util;

import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Normalizes and validates hierarchical folder and Markdown file paths.
 */
public final class PathValidationUtils {

    private PathValidationUtils() {
    }

    public static String normalizeFolderPath(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String cleaned = raw.replace('\\', '/').trim();
        List<String> segments = Arrays.stream(cleaned.split("/"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        for (String seg : segments) {
            if (".".equals(seg) || "..".equals(seg)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid folder segment: " + seg);
            }
        }
        return String.join("/", segments);
    }

    public static String normalizeMarkdownFileName(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Note file name is required");
        }
        String cleaned = raw.replace('\\', '/').trim();
        int lastSlash = cleaned.lastIndexOf('/');
        if (lastSlash >= 0) {
            cleaned = cleaned.substring(lastSlash + 1).trim();
        }
        if (!StringUtils.hasText(cleaned) || ".".equals(cleaned) || "..".equals(cleaned)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid note file name");
        }
        if (!cleaned.toLowerCase().endsWith(".md")) {
            cleaned = cleaned + ".md";
        }
        return cleaned;
    }

    public static ResolvedNotePath resolveNotePath(String fullPath, String folderPath, String fileName, String courseTitle) {
        String resolvedFolder;
        String resolvedFile;

        if (StringUtils.hasText(fullPath)) {
            String sanitized = fullPath.replace('\\', '/').trim();
            int lastSlash = sanitized.lastIndexOf('/');
            if (lastSlash >= 0) {
                resolvedFolder = normalizeFolderPath(sanitized.substring(0, lastSlash));
                resolvedFile = normalizeMarkdownFileName(sanitized.substring(lastSlash + 1));
            } else {
                resolvedFolder = StringUtils.hasText(folderPath)
                        ? normalizeFolderPath(folderPath)
                        : normalizeFolderPath(courseTitle);
                resolvedFile = normalizeMarkdownFileName(sanitized);
            }
        } else {
            resolvedFolder = StringUtils.hasText(folderPath)
                    ? normalizeFolderPath(folderPath)
                    : normalizeFolderPath(courseTitle);
            resolvedFile = normalizeMarkdownFileName(fileName);
        }

        String resolvedFullPath = resolvedFolder.isEmpty() ? resolvedFile : resolvedFolder + "/" + resolvedFile;
        return new ResolvedNotePath(resolvedFolder, resolvedFile, resolvedFullPath);
    }

    public static boolean isExactOrDescendant(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    public static String replacePrefix(String path, String oldPrefix, String newPrefix) {
        if (path.equals(oldPrefix)) {
            return newPrefix;
        }
        return newPrefix + path.substring(oldPrefix.length());
    }

    public record ResolvedNotePath(String folderPath, String fileName, String fullPath) {
    }
}
