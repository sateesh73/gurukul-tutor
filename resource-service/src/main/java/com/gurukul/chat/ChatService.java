package com.gurukul.chat;

import com.gurukul.attendance.AttendanceService;
import com.gurukul.dto.ChatMessageDto;
import com.gurukul.dto.ChatRoomDto;
import com.gurukul.dto.ChatRoomType;
import com.gurukul.dto.ChatSessionDto;
import com.gurukul.dto.CourseRosterDto;
import com.gurukul.dto.CreateChatRoomRequest;
import com.gurukul.dto.SendChatMessageRequest;
import com.gurukul.notifications.NotificationService;
import com.gurukul.search.SearchService;
import com.gurukul.util.CorrelationUtils;
import com.gurukul.util.SlugUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private final ChatRoomRepository roomRepository;
    private final ChatMessageRepository messageRepository;
    private final RocketChatClient rocketChatClient;
    private final SearchService searchService;
    private final NotificationService notificationService;
    private final AttendanceService attendanceService;

    public ChatSessionDto getSession(String userId, String username, String email, boolean isStaff) {
        Optional<String> token = rocketChatClient.createOrGetLoginToken(username, email, username, isStaff);
        return new ChatSessionDto(
                rocketChatClient.isConfigured() && token.isPresent(),
                rocketChatClient.getPublicUrl(),
                token.orElse(null),
                username,
                userId
        );
    }

    public List<ChatRoomDto> listRooms(Long companyId, String userId, String username) {
        return roomRepository.findAccessibleRooms(companyId, userId, username)
                .stream()
                .map(this::toRoomDto)
                .toList();
    }

    public ChatRoomDto getOrCreateCourseRoom(Long companyId, String userId, String username,
                                             String courseId, String courseTitle) {
        String normalizedCourseId = courseId.trim();
        Optional<ChatRoom> existing = roomRepository.findByCompanyIdAndCourseIdAndRoomType(
                companyId, normalizedCourseId, ChatRoomType.COURSE_DISCUSSION);

        if (existing.isPresent()) {
            ChatRoom room = existing.get();
            boolean changed = room.getMemberUserIds().add(userId);
            changed |= room.getMemberUsernames().add(username);
            if (StringUtils.hasText(courseTitle) && !courseTitle.trim().equals(room.getCourseTitle())) {
                room.setCourseTitle(courseTitle.trim());
                changed = true;
            }
            return toRoomDto(changed ? roomRepository.save(room) : room);
        }

        String roomName = StringUtils.hasText(courseTitle)
                ? courseTitle.trim() + " · Discussion"
                : "Course " + normalizedCourseId + " · Discussion";
        String rcSlug = "course-" + companyId + "-" + normalizedCourseId;
        Optional<String> rcRoomId = rocketChatClient.createPrivateGroup(rcSlug, List.of(username));

        Instant now = Instant.now();
        ChatRoom created = roomRepository.save(ChatRoom.builder()
                .companyId(companyId)
                .name(roomName)
                .roomType(ChatRoomType.COURSE_DISCUSSION)
                .courseId(normalizedCourseId)
                .courseTitle(StringUtils.hasText(courseTitle) ? courseTitle.trim() : null)
                .createdByUserId(userId)
                .createdByUsername(username)
                .memberUserIds(new HashSet<>(Set.of(userId)))
                .memberUsernames(new HashSet<>(Set.of(username)))
                .rocketChatRoomId(rcRoomId.orElse(null))
                .rocketChatRoomName(rcRoomId.isPresent() ? rcSlug : null)
                .createdAt(now)
                .updatedAt(now)
                .build());
        return toRoomDto(created);
    }

    public ChatRoomDto createRoom(Long companyId, String userId, String username, CreateChatRoomRequest req) {
        ChatRoomType type = req.roomType() != null ? req.roomType() : ChatRoomType.STUDY_GROUP;
        Set<String> memberIds = new HashSet<>(Set.of(userId));
        Set<String> memberUsernames = new HashSet<>(Set.of(username));
        if (req.memberUsernames() != null) {
            for (String m : req.memberUsernames()) {
                if (StringUtils.hasText(m)) {
                    memberUsernames.add(m.trim());
                }
            }
        }

        String rcSlug = "grp-" + companyId + "-" + SlugUtils.toSlug(req.name(), "study-group");
        Optional<String> rcRoomId = rocketChatClient.createPrivateGroup(rcSlug, List.copyOf(memberUsernames));
        log.info("[corrId={}] CHAT_ROOM_CREATED roomType={} name='{}' companyId={} rocketSynced={}",
                CorrelationUtils.currentOrNone(), type, req.name().trim(), companyId, rcRoomId.isPresent());

        Instant now = Instant.now();
        ChatRoom created = roomRepository.save(ChatRoom.builder()
                .companyId(companyId)
                .name(req.name().trim())
                .roomType(type)
                .courseId(StringUtils.hasText(req.courseId()) ? req.courseId().trim() : null)
                .courseTitle(StringUtils.hasText(req.courseTitle()) ? req.courseTitle().trim() : null)
                .createdByUserId(userId)
                .createdByUsername(username)
                .memberUserIds(memberIds)
                .memberUsernames(memberUsernames)
                .rocketChatRoomId(rcRoomId.orElse(null))
                .rocketChatRoomName(rcRoomId.isPresent() ? rcSlug : null)
                .createdAt(now)
                .updatedAt(now)
                .build());
        return toRoomDto(created);
    }

    public ChatRoomDto joinRoom(Long companyId, String userId, String username, String roomId) {
        ChatRoom room = roomRepository.findByRoomIdAndCompanyId(roomId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chat room not found"));
        room.getMemberUserIds().add(userId);
        room.getMemberUsernames().add(username);
        room.setUpdatedAt(Instant.now());
        return toRoomDto(roomRepository.save(room));
    }

    public List<ChatMessageDto> listMessages(Long companyId, String userId, String username, String roomId) {
        ChatRoom room = roomRepository.findByRoomIdAndCompanyId(roomId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chat room not found"));
        if (!canAccessRoom(room, userId, username)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this private chat room");
        }
        return messageRepository.findByRoomIdAndCompanyIdOrderByCreatedAtAsc(roomId, companyId)
                .stream()
                .map(this::toMessageDto)
                .toList();
    }

    public ChatMessageDto sendMessage(Long companyId, String userId, String username, String role,
                                      String roomId, SendChatMessageRequest req) {
        ChatRoom room = roomRepository.findByRoomIdAndCompanyId(roomId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chat room not found"));
        if (!canAccessRoom(room, userId, username)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this private chat room");
        }

        Instant now = Instant.now();
        ChatMessage saved = messageRepository.save(ChatMessage.builder()
                .roomId(roomId)
                .companyId(companyId)
                .senderUserId(userId)
                .senderUsername(username)
                .senderRole(role)
                .content(req.content().trim())
                .courseId(room.getCourseId())
                .createdAt(now)
                .build());

        room.setUpdatedAt(now);
        roomRepository.save(room);

        if (StringUtils.hasText(room.getRocketChatRoomId())) {
            rocketChatClient.postMessage(room.getRocketChatRoomId(), "[" + username + "] " + req.content().trim());
        }

        searchService.indexChatMessage(saved.getMessageId(), companyId, roomId, username, saved.getContent(), saved.getCourseId());
        String preview = saved.getContent().length() > 80
                ? saved.getContent().substring(0, 80) + "..."
                : saved.getContent();
        Set<String> notifiedIds = new HashSet<>();
        notifiedIds.add(userId);
        for (String memberId : room.getMemberUserIds()) {
            if (notifiedIds.add(memberId)) {
                notificationService.notifyUserAsync(
                        companyId, memberId, null, "CHAT_MESSAGE",
                        "New message in " + room.getName(), username + ": " + preview, "/chat");
            }
        }
        if (room.getRoomType() == ChatRoomType.COURSE_DISCUSSION && StringUtils.hasText(room.getCourseId())) {
            for (CourseRosterDto member : attendanceService.listRoster(companyId, room.getCourseId())) {
                if (notifiedIds.add(member.studentUserId())) {
                    notificationService.notifyUserAsync(
                            companyId, member.studentUserId(), member.studentUsername(), "COURSE_CHAT",
                            "New doubt/reply in " + room.getName(), username + ": " + preview, "/courses");
                }
            }
        }
        return toMessageDto(saved);
    }

    private boolean canAccessRoom(ChatRoom room, String userId, String username) {
        if (room.getRoomType() == ChatRoomType.COURSE_DISCUSSION) {
            return true;
        }
        return userId.equals(room.getCreatedByUserId())
                || room.getMemberUserIds().contains(userId)
                || room.getMemberUsernames().contains(username);
    }

    private ChatRoomDto toRoomDto(ChatRoom r) {
        return new ChatRoomDto(
                r.getRoomId(), r.getCompanyId(), r.getName(), r.getRoomType(),
                r.getCourseId(), r.getCourseTitle(), r.getCreatedByUserId(), r.getCreatedByUsername(),
                r.getMemberUserIds(), r.getMemberUsernames(),
                r.getRocketChatRoomId(), r.getRocketChatRoomName(),
                r.getCreatedAt(), r.getUpdatedAt());
    }

    private ChatMessageDto toMessageDto(ChatMessage m) {
        return new ChatMessageDto(
                m.getMessageId(), m.getRoomId(), m.getCompanyId(),
                m.getSenderUserId(), m.getSenderUsername(), m.getSenderRole(),
                m.getContent(), m.getCourseId(), m.getCreatedAt());
    }
}
