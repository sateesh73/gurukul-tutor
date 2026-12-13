package com.gurukul.studio;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * WebRTC signaling, presence, ICE server config, and session persistence coordinator
 * for Gurukul Live Video rooms.
 */
@Service
public class VideoSignalingService {

    private static final long PEER_TTL_SECONDS = 45;

    public record PeerInfo(String peerId, String displayName, boolean moderator, long lastSeenEpoch) {}

    public record SignalMessage(String fromPeerId, String fromName, String type, String payload) {}

    public record ActiveRoomSummary(String roomName, Long companyId, int participantCount, Instant startedAt) {}

    public record VideoSessionSummary(
            String sessionId,
            String roomName,
            String hostUsername,
            int participantCount,
            String status,
            Instant startedAt,
            Instant endedAt,
            String recordingAttachedCourseId,
            String recordingLessonId,
            String recordingTitle
    ) {}

    private static final class Room {
        final Long companyId;
        final Instant startedAt = Instant.now();
        final Map<String, PeerInfo> peers = new ConcurrentHashMap<>();
        final Map<String, Queue<SignalMessage>> queues = new ConcurrentHashMap<>();

        Room(Long companyId) {
            this.companyId = companyId;
        }
    }

    private final Map<String, Room> rooms = new ConcurrentHashMap<>();
    private final VideoSessionRecordRepository sessionRepository;
    private final String stunUrl;
    private final String turnUrl;
    private final String turnUsername;
    private final String turnCredential;

    public VideoSignalingService(
            ObjectProvider<VideoSessionRecordRepository> sessionRepositoryProvider,
            @Value("${app.video.stun-url:stun:localhost:3478}") String stunUrl,
            @Value("${app.video.turn-url:}") String turnUrl,
            @Value("${app.video.turn-username:}") String turnUsername,
            @Value("${app.video.turn-credential:}") String turnCredential) {
        this.sessionRepository = sessionRepositoryProvider.getIfAvailable();
        this.stunUrl = stunUrl;
        this.turnUrl = turnUrl;
        this.turnUsername = turnUsername;
        this.turnCredential = turnCredential;
    }

    public List<Map<String, Object>> getIceServers() {
        List<Map<String, Object>> servers = new ArrayList<>();
        if (StringUtils.hasText(stunUrl)) {
            servers.add(Map.of("urls", stunUrl.trim()));
        }
        if (StringUtils.hasText(turnUrl)) {
            Map<String, Object> turn = new LinkedHashMap<>();
            turn.put("urls", turnUrl.trim());
            if (StringUtils.hasText(turnUsername)) {
                turn.put("username", turnUsername);
            }
            if (StringUtils.hasText(turnCredential)) {
                turn.put("credential", turnCredential);
            }
            servers.add(turn);
        }
        return servers;
    }

    public List<PeerInfo> join(String roomName, String peerId, String displayName, boolean moderator) {
        return join(null, roomName, peerId, displayName, moderator);
    }

    public List<PeerInfo> join(Long companyId, String roomName, String peerId, String displayName, boolean moderator) {
        Room room = rooms.computeIfAbsent(roomName, k -> new Room(companyId));
        pruneStale(room);
        long now = Instant.now().getEpochSecond();
        room.peers.put(peerId, new PeerInfo(peerId, displayName, moderator, now));
        room.queues.computeIfAbsent(peerId, k -> new ConcurrentLinkedQueue<>());
        recordJoinInMongo(companyId, roomName, displayName, moderator);
        return activePeersExcluding(room, peerId);
    }

    public void sendSignal(String roomName, String fromPeerId, String toPeerId, String type, String payload) {
        Room room = rooms.get(roomName);
        if (room == null) return;
        PeerInfo sender = room.peers.get(fromPeerId);
        String fromName = sender != null ? sender.displayName() : fromPeerId;
        Queue<SignalMessage> targetQueue = room.queues.get(toPeerId);
        if (targetQueue != null) {
            targetQueue.offer(new SignalMessage(fromPeerId, fromName, type, payload));
        }
    }

    public PollResult poll(String roomName, String peerId, String displayName, boolean moderator) {
        Room room = rooms.computeIfAbsent(roomName, k -> new Room(null));
        long now = Instant.now().getEpochSecond();
        room.peers.put(peerId, new PeerInfo(peerId, displayName, moderator, now));
        pruneStale(room);

        Queue<SignalMessage> queue = room.queues.computeIfAbsent(peerId, k -> new ConcurrentLinkedQueue<>());
        List<SignalMessage> drained = new ArrayList<>();
        SignalMessage msg;
        while ((msg = queue.poll()) != null) {
            drained.add(msg);
        }
        return new PollResult(drained, activePeersExcluding(room, peerId));
    }

    public void leave(String roomName, String peerId) {
        Room room = rooms.get(roomName);
        if (room == null) return;
        room.peers.remove(peerId);
        room.queues.remove(peerId);
        if (room.peers.isEmpty()) {
            rooms.remove(roomName);
            markSessionEndedInMongo(roomName);
        }
    }

    public void kickPeer(String roomName, String targetPeerId, String moderatorName) {
        Room room = rooms.get(roomName);
        if (room == null || !StringUtils.hasText(targetPeerId)) return;
        Queue<SignalMessage> queue = room.queues.get(targetPeerId);
        if (queue != null) {
            queue.offer(new SignalMessage("moderator", moderatorName, "kicked", ""));
        }
        room.peers.remove(targetPeerId);
    }

    public void endRoom(String roomName, String moderatorName) {
        Room room = rooms.remove(roomName);
        if (room != null) {
            room.queues.values().forEach(q ->
                    q.offer(new SignalMessage("moderator", moderatorName, "room-ended", "")));
            room.peers.clear();
        }
        markSessionEndedInMongo(roomName);
    }

    public List<ActiveRoomSummary> listActiveRooms(Long companyId) {
        List<ActiveRoomSummary> result = new ArrayList<>();
        rooms.forEach((name, room) -> {
            pruneStale(room);
            if ((companyId == null || companyId.equals(room.companyId)) && !room.peers.isEmpty()) {
                result.add(new ActiveRoomSummary(name, room.companyId, room.peers.size(), room.startedAt));
            }
        });
        return result;
    }

    public void markRecordingAttached(String roomName, String courseId, String lessonId, String title) {
        if (sessionRepository == null || !StringUtils.hasText(roomName)) return;
        try {
            sessionRepository.findFirstByRoomNameAndStatusOrderByStartedAtDesc(roomName, "ACTIVE")
                    .or(() -> sessionRepository.findFirstByRoomNameAndStatusOrderByStartedAtDesc(roomName, "ENDED"))
                    .ifPresent(record -> {
                        record.setRecordingAttachedCourseId(courseId);
                        record.setRecordingLessonId(lessonId);
                        record.setRecordingTitle(title);
                        record.setRecordedAt(Instant.now());
                        sessionRepository.save(record);
                    });
        } catch (Exception ignored) {
            // Best-effort persistence
        }
    }

    public List<VideoSessionSummary> listSessionHistory(Long companyId) {
        if (sessionRepository == null || companyId == null) {
            return List.of();
        }
        return sessionRepository.findTop20ByCompanyIdOrderByStartedAtDesc(companyId).stream()
                .map(s -> new VideoSessionSummary(
                        s.getSessionId(),
                        s.getRoomName(),
                        s.getHostUsername(),
                        s.getParticipantUsernames() != null ? s.getParticipantUsernames().size() : 0,
                        s.getStatus(),
                        s.getStartedAt(),
                        s.getEndedAt(),
                        s.getRecordingAttachedCourseId(),
                        s.getRecordingLessonId(),
                        s.getRecordingTitle()
                ))
                .toList();
    }

    private void recordJoinInMongo(Long companyId, String roomName, String displayName, boolean moderator) {
        if (sessionRepository == null || companyId == null) return;
        try {
            VideoSessionRecord record = sessionRepository
                    .findFirstByRoomNameAndStatusOrderByStartedAtDesc(roomName, "ACTIVE")
                    .orElseGet(() -> VideoSessionRecord.builder()
                            .companyId(companyId)
                            .roomName(roomName)
                            .hostUsername(moderator ? displayName : null)
                            .participantUsernames(new LinkedHashSet<>())
                            .status("ACTIVE")
                            .startedAt(Instant.now())
                            .build());
            if (record.getHostUsername() == null && moderator) {
                record.setHostUsername(displayName);
            }
            if (StringUtils.hasText(displayName)) {
                record.getParticipantUsernames().add(displayName);
            }
            sessionRepository.save(record);
        } catch (Exception ignored) {
            // Best-effort persistence so signaling never blocks
        }
    }

    private void markSessionEndedInMongo(String roomName) {
        if (sessionRepository == null) return;
        try {
            sessionRepository.findFirstByRoomNameAndStatusOrderByStartedAtDesc(roomName, "ACTIVE")
                    .ifPresent(record -> {
                        record.setStatus("ENDED");
                        record.setEndedAt(Instant.now());
                        sessionRepository.save(record);
                    });
        } catch (Exception ignored) {
            // Best-effort persistence
        }
    }

    private void pruneStale(Room room) {
        long cutoff = Instant.now().getEpochSecond() - PEER_TTL_SECONDS;
        room.peers.entrySet().removeIf(e -> {
            if (e.getValue().lastSeenEpoch() < cutoff) {
                room.queues.remove(e.getKey());
                return true;
            }
            return false;
        });
    }

    private List<PeerInfo> activePeersExcluding(Room room, String selfPeerId) {
        return room.peers.values().stream()
                .filter(p -> !p.peerId().equals(selfPeerId))
                .toList();
    }

    public record PollResult(List<SignalMessage> signals, List<PeerInfo> peers) {}
}
