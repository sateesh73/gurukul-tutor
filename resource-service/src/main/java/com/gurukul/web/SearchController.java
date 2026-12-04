package com.gurukul.web;

import com.gurukul.dto.SearchHitDto;
import com.gurukul.dto.SearchResponseDto;
import com.gurukul.notes.CourseMaterialService;
import com.gurukul.notes.NotesService;
import com.gurukul.search.SearchService;
import com.gurukul.security.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/v1/search")
@RequiredArgsConstructor
public class SearchController {

    private final SearchService searchService;
    private final CourseMaterialService materialService;
    private final NotesService notesService;

    @GetMapping
    public SearchResponseDto search(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) String courseId) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String userId = RequestContext.resolveUserId(jwt);
        List<SearchHitDto> fallback = buildFallbackHits(companyId, userId, q, courseId);
        return searchService.search(companyId, userId, q, courseId, fallback);
    }

    private List<SearchHitDto> buildFallbackHits(Long companyId, String userId, String q, String courseId) {
        if (!StringUtils.hasText(q)) {
            return List.of();
        }
        String lower = q.trim().toLowerCase(Locale.ROOT);
        List<SearchHitDto> hits = new ArrayList<>(materialService.fallbackSearchMaterials(companyId, q, courseId));
        notesService.listNotes(userId, companyId, courseId, null).stream()
                .filter(n -> (n.fileName() != null && n.fileName().toLowerCase(Locale.ROOT).contains(lower))
                        || (n.fullPath() != null && n.fullPath().toLowerCase(Locale.ROOT).contains(lower))
                        || (n.content() != null && n.content().toLowerCase(Locale.ROOT).contains(lower)))
                .limit(15)
                .map(n -> new SearchHitDto(
                        n.noteId(),
                        "NOTE",
                        n.fileName(),
                        n.fullPath(),
                        n.courseTitle() != null ? "Course: " + n.courseTitle() : n.folderPath(),
                        n.courseId() != null ? n.courseId() : "",
                        n.courseTitle() != null ? n.courseTitle() : ""
                ))
                .forEach(hits::add);
        return hits;
    }
}
