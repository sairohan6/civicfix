package com.civicfix.issue.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Append-only. A null actor means the system acted. */
@Entity
@Table(name = "status_history")
public class StatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long issueId;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private IssueStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private IssueStatus toStatus;

    @Column(updatable = false)
    private Long actorId;

    @Column(updatable = false)
    private String note;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected StatusHistory() {}

    StatusHistory(Long issueId, IssueStatus from, IssueStatus to, Long actorId, String note, Instant createdAt) {
        this.issueId = issueId;
        this.fromStatus = from;
        this.toStatus = to;
        this.actorId = actorId;
        this.note = note;
        this.createdAt = createdAt;
    }

    TimelineEntry toEntry() {
        return new TimelineEntry(fromStatus, toStatus, note, createdAt);
    }
}
