package com.civicfix.verification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One citizen's answer to "is it fixed?" for one attempt. Never changed, and kept after a reopening. */
@Entity
@Table(name = "verification")
public class Verification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long issueId;

    @Column(nullable = false, updatable = false)
    private Long citizenId;

    @Column(nullable = false, updatable = false)
    private int resolutionRound;

    @Column(nullable = false, updatable = false)
    private boolean confirmed;

    @Column(updatable = false)
    private String comment;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected Verification() {}

    Verification(long issueId, long citizenId, int round, boolean confirmed, String comment, Instant createdAt) {
        this.issueId = issueId;
        this.citizenId = citizenId;
        this.resolutionRound = round;
        this.confirmed = confirmed;
        this.comment = comment;
        this.createdAt = createdAt;
    }

    Long getCitizenId() {
        return citizenId;
    }

    int getResolutionRound() {
        return resolutionRound;
    }

    boolean isConfirmed() {
        return confirmed;
    }

    String getComment() {
        return comment;
    }

    Instant getCreatedAt() {
        return createdAt;
    }
}
