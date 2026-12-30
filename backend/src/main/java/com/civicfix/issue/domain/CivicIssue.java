package com.civicfix.issue.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

/**
 * One physical problem. Severity, priority and merge columns exist in the table with defaults and are
 * mapped when their milestones need them. There is no public way to change the status: see
 * {@link IssueLifecycleService}.
 */
@Entity
@Table(name = "civic_issue")
public class CivicIssue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false)
    private Long departmentId;

    @JdbcTypeCode(SqlTypes.GEOGRAPHY)
    @Column(nullable = false, updatable = false, columnDefinition = "geography(Point,4326)")
    private Point location;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IssueStatus status;

    @Enumerated(EnumType.STRING)
    private ClosureReason closureReason;

    @Column(nullable = false)
    private Instant dueAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private long version;

    protected CivicIssue() {}

    CivicIssue(Category category, Point location, Instant now) {
        this.category = category;
        this.departmentId = category.getDepartmentId();
        this.location = location;
        this.status = IssueStatus.REPORTED;
        this.dueAt = now.plus(category.sla());
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public Category getCategory() {
        return category;
    }

    public IssueStatus getStatus() {
        return status;
    }

    public ClosureReason getClosureReason() {
        return closureReason;
    }
}
