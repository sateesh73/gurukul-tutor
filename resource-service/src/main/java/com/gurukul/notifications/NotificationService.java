package com.gurukul.notifications;

import com.gurukul.dto.NotificationDto;
import com.gurukul.dto.NotificationInboxDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final AppNotificationRepository repository;

    public void notifyUser(Long companyId, String recipientUserId, String recipientUsername,
                           String type, String title, String message, String linkPath) {
        repository.save(AppNotification.builder()
                .companyId(companyId)
                .recipientUserId(recipientUserId)
                .recipientUsername(recipientUsername)
                .type(type)
                .title(title)
                .message(message)
                .linkPath(linkPath)
                .read(false)
                .createdAt(Instant.now())
                .build());
    }

    @Async
    public void notifyUserAsync(Long companyId, String recipientUserId, String recipientUsername,
                                String type, String title, String message, String linkPath) {
        notifyUser(companyId, recipientUserId, recipientUsername, type, title, message, linkPath);
    }

    public NotificationInboxDto getInbox(Long companyId, String userId, String username) {
        List<NotificationDto> items = repository.findForRecipient(companyId, userId, username)
                .stream()
                .limit(30)
                .map(this::toDto)
                .toList();
        long unread = items.stream().filter(n -> !n.read()).count();
        return new NotificationInboxDto(unread, items);
    }

    public NotificationDto markRead(Long companyId, String userId, String username, String notificationId) {
        AppNotification notif = repository.findByNotificationIdAndCompanyId(notificationId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        if (!userId.equals(notif.getRecipientUserId()) && !username.equals(notif.getRecipientUsername())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your notification");
        }
        notif.setRead(true);
        return toDto(repository.save(notif));
    }

    public void markAllRead(Long companyId, String userId, String username) {
        List<AppNotification> unread = repository.findForRecipient(companyId, userId, username)
                .stream()
                .filter(n -> !n.isRead())
                .peek(n -> n.setRead(true))
                .toList();
        if (!unread.isEmpty()) {
            repository.saveAll(unread);
        }
    }

    private NotificationDto toDto(AppNotification n) {
        return new NotificationDto(
                n.getNotificationId(), n.getCompanyId(), n.getRecipientUserId(), n.getRecipientUsername(),
                n.getType(), n.getTitle(), n.getMessage(), n.getLinkPath(), n.isRead(), n.getCreatedAt());
    }
}
