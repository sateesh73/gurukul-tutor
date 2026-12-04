package com.gurukul.web;

import com.gurukul.chat.ChatService;
import com.gurukul.dto.ChatMessageDto;
import com.gurukul.dto.ChatRoomDto;
import com.gurukul.dto.ChatSessionDto;
import com.gurukul.dto.CreateChatRoomRequest;
import com.gurukul.dto.SendChatMessageRequest;
import com.gurukul.security.RequestContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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
        return chatService.getSession(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
                RequestContext.resolveEmail(jwt),
                RequestContext.isStaff(auth, accessContext));
    }

    @GetMapping("/rooms")
    public List<ChatRoomDto> listRooms(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext) {
        return chatService.listRooms(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt));
    }

    @PostMapping("/rooms")
    public ResponseEntity<ChatRoomDto> createRoom(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody CreateChatRoomRequest request) {
        ChatRoomDto created = chatService.createRoom(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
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
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
                courseId,
                courseTitle);
    }

    @PostMapping("/rooms/{roomId}/join")
    public ChatRoomDto joinRoom(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String roomId) {
        return chatService.joinRoom(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
                roomId);
    }

    @GetMapping("/rooms/{roomId}/messages")
    public List<ChatMessageDto> listMessages(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String roomId) {
        return chatService.listMessages(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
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
        ChatMessageDto sent = chatService.sendMessage(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
                RequestContext.resolveRole(auth, accessContext),
                roomId,
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(sent);
    }
}
