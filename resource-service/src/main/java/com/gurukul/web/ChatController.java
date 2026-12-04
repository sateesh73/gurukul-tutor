package com.gurukul.web;

import com.gurukul.chat.ChatService;
import com.gurukul.dto.ChatMessageDto;
import com.gurukul.dto.ChatRoomDto;
import com.gurukul.dto.ChatSessionDto;
import com.gurukul.dto.CreateChatRoomRequest;
import com.gurukul.dto.SendChatMessageRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @GetMapping("/session")
    public ChatSessionDto getSession(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext) {
        String email = jwt != null ? jwt.getClaimAsString("email") : null;
        return chatService.getSession(resolveUserId(jwt), resolveUsername(jwt), email, isStaff(auth, accessContext));
    }

    @GetMapping("/rooms")
    public List<ChatRoomDto> listRooms(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext) {
        return chatService.listRooms(resolveCompanyId(jwt, companyContext), resolveUserId(jwt), resolveUsername(jwt));
    }

    @PostMapping("/rooms")
    public ResponseEntity<ChatRoomDto> createRoom(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody CreateChatRoomRequest request) {
        ChatRoomDto created = chatService.createRoom(
                resolveCompanyId(jwt, companyContext),
                resolveUserId(jwt),
                resolveUsername(jwt),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/rooms/course")
    public ChatRoomDto getOrCreateCourseRoom(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam String courseId,
            @RequestParam(required = false) String courseTitle) {
        return chatService.getOrCreateCourseRoom(
                resolveCompanyId(jwt, companyContext),
                resolveUserId(jwt),
                resolveUsername(jwt),
                courseId,
                courseTitle);
    }

    @PostMapping("/rooms/{roomId}/join")
    public ChatRoomDto joinRoom(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String roomId) {
        return chatService.joinRoom(
                resolveCompanyId(jwt, companyContext),
                resolveUserId(jwt),
                resolveUsername(jwt),
                roomId);
    }

    @GetMapping("/rooms/{roomId}/messages")
    public List<ChatMessageDto> listMessages(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String roomId) {
        return chatService.listMessages(
                resolveCompanyId(jwt, companyContext),
                resolveUserId(jwt),
                resolveUsername(jwt),
                roomId);
    }

    @PostMapping("/rooms/{roomId}/messages")
    public ResponseEntity<ChatMessageDto> sendMessage(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @PathVariable String roomId,
            @Valid @RequestBody SendChatMessageRequest request) {
        String role = resolveRole(auth, accessContext);
        ChatMessageDto sent = chatService.sendMessage(
                resolveCompanyId(jwt, companyContext),
                resolveUserId(jwt),
                resolveUsername(jwt),
                role,
                roomId,
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(sent);
    }

    private boolean isStaff(Authentication auth, String accessContext) {
        if (StringUtils.hasText(accessContext)) {
            String upper = accessContext.trim().toUpperCase();
            return "ADMIN".equals(upper) || "ASSOCIATE".equals(upper) || "TEACHER".equals(upper) || "GURUKUL_ADMIN".equals(upper);
        }
        return auth != null && auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", "").toUpperCase())
                .anyMatch(r -> r.equals("GURUKUL_ADMIN") || r.equals("ADMIN") || r.equals("ASSOCIATE") || r.equals("TEACHER"));
    }

    private String resolveRole(Authentication auth, String accessContext) {
        if (StringUtils.hasText(accessContext)) {
            return accessContext.trim().toUpperCase();
        }
        if (auth != null && !auth.getAuthorities().isEmpty()) {
            return auth.getAuthorities().iterator().next().getAuthority().replace("ROLE_", "").toUpperCase();
        }
        return "STUDENT";
    }

    private String resolveUserId(Jwt jwt) {
        if (jwt != null) {
            if (StringUtils.hasText(jwt.getSubject())) return jwt.getSubject().trim();
            String userId = jwt.getClaimAsString("user_id");
            if (StringUtils.hasText(userId)) return userId.trim();
            String username = jwt.getClaimAsString("preferred_username");
            if (StringUtils.hasText(username)) return username.trim();
        }
        return "anonymous";
    }

    private String resolveUsername(Jwt jwt) {
        if (jwt != null && StringUtils.hasText(jwt.getClaimAsString("preferred_username"))) {
            return jwt.getClaimAsString("preferred_username").trim();
        }
        return resolveUserId(jwt);
    }

    private Long resolveCompanyId(Jwt jwt, String companyContext) {
        if (StringUtils.hasText(companyContext)) {
            return Long.parseLong(companyContext.trim());
        }
        if (jwt != null) {
            Object claim = jwt.getClaim("company_id");
            if (claim instanceof Number n) return n.longValue();
            if (claim instanceof String s && StringUtils.hasText(s)) return Long.parseLong(s.trim());
        }
        return 1L;
    }
}
