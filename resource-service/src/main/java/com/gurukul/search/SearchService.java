package com.gurukul.search;

import com.gurukul.dto.SearchHitDto;
import com.gurukul.dto.SearchResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SearchService {

    static final String IDX_MATERIALS = "gurukul_materials";
    static final String IDX_NOTES = "gurukul_notes";
    static final String IDX_CHAT = "gurukul_chat";

    private final SearchClient searchClient;

    @Async
    public void indexMaterial(String materialId, Long companyId, String courseId, String courseTitle,
                              String title, String description, String fileName, String extractedText) {
        searchClient.indexDocument(IDX_MATERIALS, Map.of(
                "id", materialId,
                "companyId", companyId,
                "courseId", courseId != null ? courseId : "",
                "courseTitle", courseTitle != null ? courseTitle : "",
                "title", title != null ? title : fileName,
                "description", description != null ? description : "",
                "fileName", fileName != null ? fileName : "",
                "body", extractedText != null ? extractedText : ""
        ));
    }

    @Async
    public void deleteMaterial(String materialId) {
        searchClient.deleteDocument(IDX_MATERIALS, materialId);
    }

    @Async
    public void indexNote(String noteId, Long companyId, String userId, String fullPath,
                          String fileName, String content, String courseId, String courseTitle) {
        String plain = content != null ? content.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim() : "";
        searchClient.indexDocument(IDX_NOTES, Map.of(
                "id", noteId,
                "companyId", companyId,
                "userId", userId,
                "fullPath", fullPath != null ? fullPath : "",
                "fileName", fileName != null ? fileName : "",
                "courseId", courseId != null ? courseId : "",
                "courseTitle", courseTitle != null ? courseTitle : "",
                "body", plain
        ));
    }

    @Async
    public void deleteNote(String noteId) {
        searchClient.deleteDocument(IDX_NOTES, noteId);
    }

    @Async
    public void indexChatMessage(String messageId, Long companyId, String roomId,
                                 String senderUsername, String content, String courseId) {
        searchClient.indexDocument(IDX_CHAT, Map.of(
                "id", messageId,
                "companyId", companyId,
                "roomId", roomId != null ? roomId : "",
                "senderUsername", senderUsername != null ? senderUsername : "",
                "courseId", courseId != null ? courseId : "",
                "body", content != null ? content : ""
        ));
    }

    public SearchResponseDto search(Long companyId, String userId, String query, String courseId,
                                    List<SearchHitDto> fallbackHits) {
        if (!StringUtils.hasText(query)) {
            return new SearchResponseDto("", searchClient.isEnabled() ? "meilisearch" : "mongodb", List.of());
        }
        String q = query.trim();
        Optional<List<Map<String, Object>>> matHits = searchClient.searchIndex(IDX_MATERIALS, q, 15);
        Optional<List<Map<String, Object>>> noteHits = searchClient.searchIndex(IDX_NOTES, q, 15);
        Optional<List<Map<String, Object>>> chatHits = searchClient.searchIndex(IDX_CHAT, q, 10);

        if (matHits.isEmpty() && noteHits.isEmpty() && chatHits.isEmpty()) {
            return new SearchResponseDto(q, "mongodb-fallback", fallbackHits);
        }

        List<SearchHitDto> combined = new ArrayList<>();
        matHits.ifPresent(rows -> rows.stream()
                .filter(m -> matchesCompanyAndCourse(m, companyId, courseId))
                .map(m -> new SearchHitDto(
                        str(m.get("id")),
                        "MATERIAL",
                        str(m.get("title")),
                        str(m.get("fileName")),
                        truncate(str(m.get("description")).isEmpty() ? str(m.get("body")) : str(m.get("description"))),
                        str(m.get("courseId")),
                        str(m.get("courseTitle"))
                ))
                .forEach(combined::add));

        noteHits.ifPresent(rows -> rows.stream()
                .filter(n -> matchesCompanyAndCourse(n, companyId, courseId))
                .filter(n -> Objects.equals(userId, str(n.get("userId"))))
                .map(n -> new SearchHitDto(
                        str(n.get("id")),
                        "NOTE",
                        str(n.get("fileName")),
                        str(n.get("fullPath")),
                        truncate(str(n.get("body"))),
                        str(n.get("courseId")),
                        str(n.get("courseTitle"))
                ))
                .forEach(combined::add));

        chatHits.ifPresent(rows -> rows.stream()
                .filter(c -> matchesCompanyAndCourse(c, companyId, courseId))
                .map(c -> new SearchHitDto(
                        str(c.get("id")),
                        "CHAT",
                        "Discussion by " + str(c.get("senderUsername")),
                        str(c.get("roomId")),
                        truncate(str(c.get("body"))),
                        str(c.get("courseId")),
                        ""
                ))
                .forEach(combined::add));

        return new SearchResponseDto(q, "meilisearch", combined);
    }

    private boolean matchesCompanyAndCourse(Map<String, Object> doc, Long companyId, String courseId) {
        Object cid = doc.get("companyId");
        boolean companyMatch = cid instanceof Number n && n.longValue() == companyId;
        if (!companyMatch) return false;
        if (StringUtils.hasText(courseId)) {
            return courseId.trim().equals(str(doc.get("courseId")));
        }
        return true;
    }

    private String str(Object o) {
        return o != null ? String.valueOf(o) : "";
    }

    private String truncate(String s) {
        if (s == null) return "";
        return s.length() > 140 ? s.substring(0, 140) + "..." : s;
    }
}
