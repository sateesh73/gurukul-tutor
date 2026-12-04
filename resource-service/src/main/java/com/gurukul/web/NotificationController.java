package com.gurukul.web;

import com.gurukul.dto.NotificationDto;
import com.gurukul.dto.NotificationInboxDto;
import com.gurukul.notifications.NotificationService;
import com.gurukul.security.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public NotificationInboxDto getInbox(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext) {
        return notificationService.getInbox(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt));
    }

    @PostMapping("/{notificationId}/read")
    public NotificationDto markRead(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String notificationId) {
        return notificationService.markRead(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
                notificationId);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext) {
        notificationService.markAllRead(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt));
    }
}
