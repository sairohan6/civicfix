package com.civicfix.notification.domain;

/** Decides which page a notification opens. */
public enum NotificationType {
    /** For the people who reported the issue. */
    REPORT_UPDATE,
    TASK_ASSIGNED,
    /** The worker no longer has access to the issue. */
    TASK_REMOVED,
    /** For admins. */
    ISSUE_ALERT
}
