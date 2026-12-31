package com.civicfix.report.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

/** One citizen's account of a problem. Immutable, except that a merge can move it to another issue. */
@Entity
@Table(name = "report")
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long issueId;

    @Column(nullable = false, updatable = false)
    private Long reporterId;

    @Column(nullable = false, updatable = false)
    private String description;

    @JdbcTypeCode(SqlTypes.GEOGRAPHY)
    @Column(nullable = false, updatable = false, columnDefinition = "geography(Point,4326)")
    private Point location;

    @Column(name = "gps_accuracy_m", updatable = false)
    private Float gpsAccuracyM;

    @Column(nullable = false, updatable = false)
    private UUID idempotencyKey;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected Report() {}

    Report(long issueId, long reporterId, NewReport input, Point location, Instant createdAt) {
        this.issueId = issueId;
        this.reporterId = reporterId;
        this.description = input.description();
        this.location = location;
        this.gpsAccuracyM = input.gpsAccuracyM();
        this.idempotencyKey = input.idempotencyKey();
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getIssueId() {
        return issueId;
    }

    public String getDescription() {
        return description;
    }

    public Point getLocation() {
        return location;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
