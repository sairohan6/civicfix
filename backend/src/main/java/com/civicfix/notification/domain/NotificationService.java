package com.civicfix.notification.domain;

import com.civicfix.common.errors.NotFoundException;
import com.civicfix.common.paging.Sorting;
import com.civicfix.notification.data.NotificationRepository;
import java.time.Clock;
import java.util.Collection;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** A person's own notifications. Someone else's give the same answer as missing ones. */
@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final Clock clock;

    NotificationService(NotificationRepository notifications, Clock clock) {
        this.notifications = notifications;
        this.clock = clock;
    }

    public Page<Notification> mine(long userId, Pageable pageable) {
        return notifications.findByUserId(userId, Sorting.allowOnly(pageable, Set.of("createdAt")));
    }

    public long countUnread(long userId) {
        return notifications.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public void markRead(long userId, long notificationId) {
        notifications.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new NotFoundException("Notification not found."))
                .markRead(clock.instant());
    }

    @Transactional
    public void markAllRead(long userId) {
        notifications.markAllRead(userId, clock.instant());
    }

    /** MANDATORY: a message is saved with the change it tells about, or not at all. */
    @Transactional(propagation = Propagation.MANDATORY)
    void send(Collection<Long> userIds, long issueId, NotificationType type, String message) {
        notifications.saveAll(userIds.stream().distinct()
                .map(userId -> new Notification(userId, issueId, type, message, clock.instant())).toList());
    }
}
