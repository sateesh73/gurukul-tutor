package com.gurukul.dto;

import java.util.List;

public record NotificationInboxDto(
        long unreadCount,
        List<NotificationDto> items
) {
}
