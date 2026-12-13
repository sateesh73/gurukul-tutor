package com.gurukul.web;

import com.gurukul.client.CourseClient;
import com.gurukul.dto.CreateNoteRequest;
import com.gurukul.dto.NoteDto;
import com.gurukul.dto.NoteVisibility;
import com.gurukul.dto.VideoSessionDto;
import com.gurukul.dto.WhiteboardSessionDto;
import com.gurukul.notes.NotesService;
import com.gurukul.security.RequestContext;
import com.gurukul.studio.VideoSignalingService;
import com.gurukul.studio.WhiteboardState;
import com.gurukul.studio.WhiteboardStateRepository;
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
import org.springframework.web.bind.annotation.PutMapping;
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
    private final CourseClient courseClient;
    private final NotesService notesService;
    private final WhiteboardStateRepository whiteboardStateRepository;
    private final VideoSignalingService videoSignalingService;

    public ClassroomStudioController(
            @Value("${app.wbo.public-url:http://localhost:8085}") String wboPublicUrl,
            @Value("${app.wbo.auth-secret:gurukul-wbo-secret-key-change-me}") String wboAuthSecret,
            CourseClient courseClient,
            NotesService notesService,
            WhiteboardStateRepository whiteboardStateRepository,
            VideoSignalingService videoSignalingService) {
        this.wboPublicUrl = wboPublicUrl.replaceAll("/+$", "");
        this.wboAuthSecret = wboAuthSecret;
        this.courseClient = courseClient;
        this.notesService = notesService;
        this.whiteboardStateRepository = whiteboardStateRepository;
        this.videoSignalingService = videoSignalingService;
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
        boolean isStaff = RequestContext.isStaff(auth, accessContext);

        String safeRoom = "Gurukul-" + companyId + "-" + SlugUtils.toSlug(roomName, "study-room");
        long now = Instant.now().getEpochSecond();
        String roomToken = JwtTokenUtils.signHs256(Map.of(
                "sub", username,
                "room", safeRoom,
                "moderator", isStaff,
                "iat", now,
                "exp", now + 7200
        ), wboAuthSecret);
        return new VideoSessionDto("/studio?room=" + safeRoom, safeRoom, roomToken, username, isStaff);
    }

    public record SaveWhiteboardNoteRequest(String roomId, String courseId, String courseTitle, String summary, NoteVisibility visibility) {}

    @PostMapping("/whiteboard/save-to-note")
    @ResponseStatus(HttpStatus.CREATED)
    public NoteDto saveWhiteboardToCourseNote(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @RequestBody SaveWhiteboardNoteRequest req) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String userId = RequestContext.resolveUserId(jwt);
        String username = RequestContext.resolveUsername(jwt);
        boolean isStaff = RequestContext.isStaff(auth, accessContext);

        String slug = SlugUtils.toSlug(req.roomId(), "general");
        String boardUrl = wboPublicUrl + "/boards/gurukul-" + companyId + "-" + slug;
        String resolvedCourseTitle = courseClient.resolveCourseTitle(req.courseId(), req.courseTitle())
                .orElse("Whiteboards");
        String fileName = "whiteboard-" + slug + "-" + (System.currentTimeMillis() % 10000) + ".md";
        String html = "<h2>Collaborative Whiteboard: " + slug + "</h2>"
                + "<p><strong>Board Link:</strong> <a href=\"" + boardUrl + "\">" + boardUrl + "</a></p>"
                + (StringUtils.hasText(req.summary()) ? "<p>" + req.summary().trim() + "</p>" : "");

        NoteVisibility vis = isStaff
                ? (req.visibility() != null ? req.visibility() : (StringUtils.hasText(req.courseId()) ? NoteVisibility.PUBLIC : NoteVisibility.PERSONAL))
                : NoteVisibility.PERSONAL;
        String targetCourseId = isStaff ? req.courseId() : null;

        return notesService.createNote(userId, companyId, username, isStaff, new CreateNoteRequest(
                null, resolvedCourseTitle, fileName, html, targetCourseId, resolvedCourseTitle, vis));
    }

    public record WhiteboardStateDto(String boardName, String elementsJson, String updatedBy, Instant updatedAt) {}

    public record SaveWhiteboardStateRequest(String roomId, String elementsJson) {}

    @GetMapping("/whiteboard/state")
    public WhiteboardStateDto getWhiteboardState(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam(defaultValue = "general") String roomId) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String boardName = "gurukul-" + companyId + "-" + SlugUtils.toSlug(roomId, "general");
        return whiteboardStateRepository.findByBoardName(boardName)
                .map(s -> new WhiteboardStateDto(s.getBoardName(), s.getElementsJson(), s.getUpdatedBy(), s.getUpdatedAt()))
                .orElseGet(() -> new WhiteboardStateDto(boardName, "[]", null, null));
    }

    @PutMapping("/whiteboard/state")
    public WhiteboardStateDto saveWhiteboardState(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestBody SaveWhiteboardStateRequest req) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String username = RequestContext.resolveUsername(jwt);
        String boardName = "gurukul-" + companyId + "-" + SlugUtils.toSlug(req.roomId(), "general");
        WhiteboardState state = whiteboardStateRepository.findByBoardName(boardName)
                .orElseGet(() -> WhiteboardState.builder()
                        .boardName(boardName)
                        .companyId(companyId)
                        .build());
        state.setElementsJson(StringUtils.hasText(req.elementsJson()) ? req.elementsJson() : "[]");
        state.setUpdatedBy(username);
        state.setUpdatedAt(Instant.now());
        WhiteboardState saved = whiteboardStateRepository.save(state);
        return new WhiteboardStateDto(saved.getBoardName(), saved.getElementsJson(), saved.getUpdatedBy(), saved.getUpdatedAt());
    }

    public record VideoJoinRequest(String roomName, String peerId) {}

    public record VideoSignalRequest(String roomName, String fromPeerId, String toPeerId, String type, String payload) {}

    public record VideoLeaveRequest(String roomName, String peerId) {}

    @PostMapping("/video/join")
    public Map<String, Object> joinVideoRoom(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @RequestBody VideoJoinRequest req) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String username = RequestContext.resolveUsername(jwt);
        boolean isStaff = RequestContext.isStaff(auth, accessContext);
        String safeRoom = "Gurukul-" + companyId + "-" + SlugUtils.toSlug(req.roomName(), "study-room");
        String peerId = StringUtils.hasText(req.peerId()) ? req.peerId() : RequestContext.resolveUserId(jwt);
        var peers = videoSignalingService.join(companyId, safeRoom, peerId, username, isStaff);
        return Map.of(
                "roomName", safeRoom,
                "peerId", peerId,
                "peers", peers,
                "iceServers", videoSignalingService.getIceServers()
        );
    }

    @GetMapping("/video/ice-config")
    public Map<String, Object> getVideoIceConfig() {
        return Map.of("iceServers", videoSignalingService.getIceServers());
    }

    @GetMapping("/video/rooms")
    public Map<String, Object> listVideoRooms(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        return Map.of(
                "activeRooms", videoSignalingService.listActiveRooms(companyId),
                "history", videoSignalingService.listSessionHistory(companyId)
        );
    }

    @PostMapping("/video/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void endVideoRoom(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @RequestBody VideoLeaveRequest req) {
        if (!RequestContext.isStaff(auth, accessContext)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Only moderators can end a live video session");
        }
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String username = RequestContext.resolveUsername(jwt);
        String safeRoom = "Gurukul-" + companyId + "-" + SlugUtils.toSlug(req.roomName(), "study-room");
        videoSignalingService.endRoom(safeRoom, username);
    }

    @PostMapping("/video/kick")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void kickVideoPeer(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @RequestBody VideoLeaveRequest req) {
        if (!RequestContext.isStaff(auth, accessContext)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Only moderators can remove participants");
        }
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String username = RequestContext.resolveUsername(jwt);
        String safeRoom = "Gurukul-" + companyId + "-" + SlugUtils.toSlug(req.roomName(), "study-room");
        videoSignalingService.kickPeer(safeRoom, req.peerId(), username);
    }

    @PostMapping("/video/signal")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void sendVideoSignal(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestBody VideoSignalRequest req) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String safeRoom = "Gurukul-" + companyId + "-" + SlugUtils.toSlug(req.roomName(), "study-room");
        videoSignalingService.sendSignal(safeRoom, req.fromPeerId(), req.toPeerId(), req.type(), req.payload());
    }

    @GetMapping("/video/signals")
    public VideoSignalingService.PollResult pollVideoSignals(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @RequestParam(defaultValue = "study-room") String roomName,
            @RequestParam String peerId) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String username = RequestContext.resolveUsername(jwt);
        boolean isStaff = RequestContext.isStaff(auth, accessContext);
        String safeRoom = "Gurukul-" + companyId + "-" + SlugUtils.toSlug(roomName, "study-room");
        return videoSignalingService.poll(safeRoom, peerId, username, isStaff);
    }

    @PostMapping("/video/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leaveVideoRoom(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestBody VideoLeaveRequest req) {
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String safeRoom = "Gurukul-" + companyId + "-" + SlugUtils.toSlug(req.roomName(), "study-room");
        videoSignalingService.leave(safeRoom, req.peerId());
    }

    public record RecordingAttachedRequest(String roomName, String courseId, String lessonId, String title) {}

    @PostMapping("/video/recording-attached")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRecordingAttached(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @RequestBody RecordingAttachedRequest req) {
        if (!RequestContext.isStaff(auth, accessContext)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Only teachers or admins can attach session recordings");
        }
        Long companyId = RequestContext.resolveCompanyId(jwt, companyContext);
        String safeRoom = req.roomName() != null && req.roomName().startsWith("Gurukul-")
                ? req.roomName()
                : "Gurukul-" + companyId + "-" + SlugUtils.toSlug(req.roomName(), "study-room");
        videoSignalingService.markRecordingAttached(safeRoom, req.courseId(), req.lessonId(), req.title());
    }
}
