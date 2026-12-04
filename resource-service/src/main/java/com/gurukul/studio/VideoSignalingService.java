package com.gurukul.studio;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Lightweight in-memory WebRTC signaling and presence coordinator for Gurukul Live Video rooms.
 */
@Service
public class VideoSignalingService {

    private static final long PEER_TTL_SECONDS = 45;

    public record PeerInfo(String peerId, String displayName, boolean moderator, long lastSeenEpoch) {}

    public record SignalMessage(String fromPeerId, String fromName, String type, String payload) {}

    private static final class Room {
        final Map<String, PeerInfo> peers = new ConcurrentHashMap<>();
        final Map<String, Queue<SignalMessage>> queues = new ConcurrentHashMap<>();
    }

    private final Map<String, Room> rooms = new ConcurrentHashMap<>();

    public List<PeerInfo> join(String roomName, String peerId, String displayName, boolean moderator) {
        Room room = rooms.computeIfAbsent(roomName, k -> new Room());
        pruneStale(room);
        long now = Instant.now().getEpochSecond();
        room.peers.put(peerId, new PeerInfo(peerId, displayName, moderator, now));
        room.queues.computeIfAbsent(peerId, k -> new ConcurrentLinkedQueue<>());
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
        Room room = rooms.computeIfAbsent(roomName, k -> new Room());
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
