package com.gurukul.web;

import com.gurukul.client.CourseClient;
import com.gurukul.dto.CreateNoteRequest;
import com.gurukul.dto.NoteDto;
import com.gurukul.dto.VideoSessionDto;
import com.gurukul.dto.WhiteboardSessionDto;
import com.gurukul.notes.NotesService;
import com.gurukul.security.RequestContext;
import com.gurukul.util.JwtTokenUtils;
import com.gurukul.util.SlugUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/studio")
public class ClassroomStudioController {

    private final String wboPublicUrl;
    private final String wboAuthSecret;
    private final String jitsiPublicUrl;
    private final String jitsiAppId;
    private final String jitsiAppSecret;
    private final CourseClient courseClient;
    private final NotesService notesService;

    public ClassroomStudioController(
            @Value("${app.wbo.public-url:http://localhost:8085}") String wboPublicUrl,
            @Value("${app.wbo.auth-secret:gurukul-wbo-secret-key-change-me}") String wboAuthSecret,
            @Value("${app.jitsi.public-url:https://meet.jit.si}") String jitsiPublicUrl,
            @Value("${app.jitsi.app-id:gurukul-tutor}") String jitsiAppId,
            @Value("${app.jitsi.app-secret:gurukul-jitsi-jwt-secret-change-me}") String jitsiAppSecret,
            CourseClient courseClient,
            NotesService notesService) {
        this.wboPublicUrl = wboPublicUrl.replaceAll("/+$", "");
        this.wboAuthSecret = wboAuthSecret;
        this.jitsiPublicUrl = jitsiPublicUrl.replaceAll("/+$", "");
        this.jitsiAppId = jitsiAppId;
        this.jitsiAppSecret = jitsiAppSecret;
        this.courseClient = courseClient;
        this.notesService = notesService;
    }

    @GetMapping("/whiteboard")
    public WhiteboardSessionDto getWhiteboardSession(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @RequestParam(defaultValue = "general") String roomId) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String username = RequestContext.resolveUsername(jwt);
        boolean isStaff = RequestContext.isStaff(auth, accessContext);

        String boardName = "gurukul-" + companyId + "-" + SlugUtils.toSlug(roomId, "general");
        String role = isStaff ? "moderator" : "editor";
        long now = Instant.now().getEpochSecond();

        String token = JwtTokenUtils.signHs256(Map.of(
                "sub", username,
                "roles", isStaff ? List.of("moderator", "editor") : List.of("editor"),
                "board", boardName,
                "iat", now,
                "exp", now + 7200
        ), wboAuthSecret);

        String url = wboPublicUrl + "/boards/" + boardName + "?token=" + token;
        return new WhiteboardSessionDto(url, boardName, token, role);
    }

    @GetMapping("/video")
    public VideoSessionDto getVideoSession(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @RequestParam(defaultValue = "study-room") String roomName) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String username = RequestContext.resolveUsername(jwt);
        String email = RequestContext.resolveEmail(jwt);
        boolean isStaff = RequestContext.isStaff(auth, accessContext);

        String safeRoom = "Gurukul-" + companyId + "-" + SlugUtils.toSlug(roomName, "study-room");
        long now = Instant.now().getEpochSecond();

        String jitsiJwt = JwtTokenUtils.signHs256(Map.of(
                "aud", "jitsi",
                "iss", jitsiAppId,
                "sub", jitsiPublicUrl.replaceFirst("^https?://", ""),
                "room", safeRoom,
                "iat", now,
                "exp", now + 7200,
                "context", Map.of(
                        "user", Map.of(
                                "name", username,
                                "email", StringUtils.hasText(email) ? email : username + "@gurukul.local",
                                "moderator", isStaff
                        )
                )
        ), jitsiAppSecret);

        String url = jitsiPublicUrl + "/" + safeRoom + "?jwt=" + jitsiJwt;
        return new VideoSessionDto(url, safeRoom, jitsiJwt, username, isStaff);
    }

    public record SaveWhiteboardNoteRequest(String roomId, String courseId, String courseTitle, String summary) {}

    @PostMapping("/whiteboard/save-to-note")
    @ResponseStatus(HttpStatus.CREATED)
    public NoteDto saveWhiteboardToCourseNote(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestBody SaveWhiteboardNoteRequest req) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String userId = RequestContext.resolveUserId(jwt);
        String username = RequestContext.resolveUsername(jwt);

        String slug = SlugUtils.toSlug(req.roomId(), "general");
        String boardUrl = wboPublicUrl + "/boards/gurukul-" + companyId + "-" + slug;
        String resolvedCourseTitle = courseClient.resolveCourseTitle(req.courseId(), req.courseTitle())
                .orElse("Whiteboards");
        String fileName = "whiteboard-" + slug + "-" + (System.currentTimeMillis() % 10000) + ".md";
        String html = "<h2>Collaborative Whiteboard: " + slug + "</h2>"
                + "<p><strong>Board Link:</strong> <a href=\"" + boardUrl + "\">" + boardUrl + "</a></p>"
                + (StringUtils.hasText(req.summary()) ? "<p>" + req.summary().trim() + "</p>" : "");

        return notesService.createNote(userId, companyId, username, new CreateNoteRequest(
                null, resolvedCourseTitle, fileName, html, req.courseId(), resolvedCourseTitle));
    }
}
