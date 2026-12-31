package com.civicfix.notification.api;

import com.civicfix.common.paging.PageResponse;
import com.civicfix.common.security.CurrentUser;
import com.civicfix.notification.domain.Notification;
import com.civicfix.notification.domain.NotificationService;
import com.civicfix.notification.domain.NotificationType;
import java.time.Instant;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {

    record NotificationResponse(
            long id, Long issueId, NotificationType type, String message, boolean read, Instant createdAt) {

        static NotificationResponse from(Notification n) {
            return new NotificationResponse(
                    n.getId(), n.getIssueId(), n.getType(), n.getMessage(), n.isRead(), n.getCreatedAt());
        }
    }

    record UnreadResponse(long unread) {}

    private final NotificationService notifications;

    NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    PageResponse<NotificationResponse> mine(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal Jwt jwt) {
        return PageResponse.from(
                notifications.mine(CurrentUser.id(jwt), pageable), NotificationResponse::from);
    }

    @GetMapping("/unread-count")
    UnreadResponse unread(@AuthenticationPrincipal Jwt jwt) {
        return new UnreadResponse(notifications.countUnread(CurrentUser.id(jwt)));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        notifications.markRead(CurrentUser.id(jwt), id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readAll(@AuthenticationPrincipal Jwt jwt) {
        notifications.markAllRead(CurrentUser.id(jwt));
    }
}
