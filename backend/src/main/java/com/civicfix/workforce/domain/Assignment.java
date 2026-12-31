package com.civicfix.workforce.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One worker's turn on one issue. The database allows one without an end per issue. */
@Entity
@Table(name = "assignment")
public class Assignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long issueId;

    @Column(nullable = false, updatable = false)
    private Long workerId;

    @Column(nullable = false, updatable = false)
    private Long assignedBy;

    @Column(nullable = false, updatable = false)
    private Instant assignedAt;

    private Instant endedAt;

    protected Assignment() {}

    Assignment(long issueId, long workerId, long assignedBy, Instant assignedAt) {
        this.issueId = issueId;
        this.workerId = workerId;
        this.assignedBy = assignedBy;
        this.assignedAt = assignedAt;
    }

    public Long getIssueId() {
        return issueId;
    }

    public Long getWorkerId() {
        return workerId;
    }
}
