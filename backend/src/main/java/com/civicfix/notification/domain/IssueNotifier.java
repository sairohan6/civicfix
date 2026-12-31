package com.civicfix.notification.domain;

import com.civicfix.identity.domain.UserService;
import com.civicfix.issue.domain.EscalationLevel;
import com.civicfix.issue.domain.EscalationReason;
import com.civicfix.issue.domain.IssueEscalated;
import com.civicfix.issue.domain.IssueMoved;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.issue.domain.IssueStatus;
import com.civicfix.issue.domain.IssueTransferred;
import com.civicfix.report.domain.ReportService;
import com.civicfix.workforce.domain.TaskChanged;
import java.util.Collection;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Decides who hears about what. The other modules only announce what happened and do not know that
 * notifications exist.
 *
 * <p>Listeners run at once, inside the sender's transaction. Messages never contain names,
 * descriptions or places, and nobody is told about their own action.
 */
@Component
class IssueNotifier {

    private final NotificationService notifications;
    private final IssueService issues;
    private final ReportService reports;
    private final UserService users;

    IssueNotifier(
            NotificationService notifications, IssueService issues, ReportService reports, UserService users) {
        this.notifications = notifications;
        this.issues = issues;
        this.reports = reports;
        this.users = users;
    }

    @EventListener
    void on(IssueMoved event) {
        String issue = name(event.issueId());
        boolean disputed = event.from() == IssueStatus.RESOLVED && event.to() == IssueStatus.UNDER_REVIEW;
        if (event.from() == null) {
            tell(users.adminIds(event.departmentId()), event, NotificationType.ISSUE_ALERT, "New report: " + issue + ".");
            return;
        }
        if (disputed) {
            tell(users.adminIds(event.departmentId()), event, NotificationType.ISSUE_ALERT,
                    "A reporter says the repair of " + issue + " did not work. It is open again.");
        }
        String update = switch (event.to()) {
            case REPORTED, ASSIGNED -> null; // Nothing that a reporter would notice yet.
            case UNDER_REVIEW -> disputed
                    ? issue + " is open again, because someone says it is not fixed."
                    : issue + " is being reviewed.";
            case IN_PROGRESS -> "Work on " + issue + " has started.";
            case RESOLVED -> issue + " was marked as repaired. Please check if it is fixed.";
            case REJECTED -> issue + " was not accepted. Your report shows the reason.";
            case CLOSED -> switch (event.closureReason()) {
                case CITIZEN_VERIFIED -> issue + " is closed. The people who reported it confirmed the repair.";
                case UNVERIFIED -> issue + " is closed, but not enough people confirmed the repair.";
                case MERGED -> issue + " is the same problem as issue #" + event.mergedIntoId()
                        + ". Your report was moved there.";
            };
        };
        if (update != null) {
            tell(reports.reporterIds(event.issueId()), event, NotificationType.REPORT_UPDATE, update);
        }
    }

    /** The old department knows, because it moved the issue. Reporters see it in their timeline. */
    @EventListener
    void on(IssueTransferred event) {
        List<Long> admins = users.adminIds(event.departmentId()).stream()
                .filter(id -> id != event.actorId()).toList();
        notifications.send(admins, event.issueId(), NotificationType.ISSUE_ALERT,
                name(event.issueId()) + " was moved to your department.");
    }

    @EventListener
    void on(TaskChanged event) {
        String issue = name(event.issueId());
        if (event.previousWorkerId() != null) {
            notifications.send(List.of(event.previousWorkerId()), event.issueId(), NotificationType.TASK_REMOVED,
                    issue + " is no longer your task.");
        }
        if (event.workerId() != null) {
            notifications.send(List.of(event.workerId()), event.issueId(), NotificationType.TASK_ASSIGNED,
                    "New task: " + issue + ".");
        }
    }

    @EventListener
    void on(IssueEscalated event) {
        String issue = name(event.issueId());
        boolean toSuper = event.level() == EscalationLevel.SUPER_ADMIN;
        String message = event.reason() == EscalationReason.REOPENED
                ? issue + " was reopened again. Repairs keep failing."
                : toSuper ? issue + " has taken more than twice the time allowed." : issue + " is overdue.";
        notifications.send(toSuper ? users.superAdminIds() : users.adminIds(event.departmentId()),
                event.issueId(), NotificationType.ISSUE_ALERT, message);
    }

    private void tell(Collection<Long> people, IssueMoved event, NotificationType type, String message) {
        notifications.send(people.stream().filter(id -> !id.equals(event.actorId())).toList(),
                event.issueId(), type, message);
    }

    private String name(long issueId) {
        return issues.summaries(List.of(issueId)).get(issueId).category() + " #" + issueId;
    }
}
