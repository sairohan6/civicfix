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
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OptimisticLock;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

/**
 * One physical problem. There is no public way to change the status: see {@link IssueLifecycleService}.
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

    /** 1 is minor, 4 is dangerous. */
    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(nullable = false)
    private int severity = 2;

    private Long mergedIntoId;

    private Instant closedAt;

    /** Counts the attempts at fixing it. Votes and after-photos belong to one attempt. */
    @Column(nullable = false)
    private int resolutionRound;

    @Column(nullable = false)
    private int reopenCount;

    /** Set only while the issue waits for confirmation, or was closed after it. */
    private Instant resolvedAt;

    @Column(nullable = false)
    private Instant dueAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** Zero unless the issue is open. Excluded from the version: a new score does not outdate a screen. */
    @OptimisticLock(excluded = true)
    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal priorityScore = BigDecimal.ZERO;

    @OptimisticLock(excluded = true)
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<PrioritySignal, BigDecimal> priorityBreakdown = Map.of();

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

    Long getDepartmentId() {
        return departmentId;
    }

    void moveToDepartment(long departmentId) {
        this.departmentId = departmentId;
    }

    Point getLocation() {
        return location;
    }

    /** Rejected issues may be spam or abuse, and a merged one is represented by its target. */
    boolean isPublic() {
        return status != IssueStatus.REJECTED && closureReason != ClosureReason.MERGED;
    }

    /** Null once the work is finished, because then there is nothing left to put in order. */
    PriorityView getPriority() {
        return IssueStatus.OPEN.contains(status) ? PriorityView.of(priorityScore, priorityBreakdown) : null;
    }

    void updatePriority(long reporters, Instant now) {
        if (!IssueStatus.OPEN.contains(status)) {
            priorityScore = BigDecimal.ZERO;
            priorityBreakdown = Map.of();
            return;
        }
        Instant clockStarted = dueAt.minus(category.sla());
        PriorityScore score = PriorityScore.of(
                severity, category.safetyWeight(), reporters, Duration.between(clockStarted, now), category.sla());
        priorityScore = score.total();
        priorityBreakdown = score.points();
    }

    int getSeverity() {
        return severity;
    }

    void setSeverity(int severity) {
        this.severity = severity;
    }

    Long getMergedIntoId() {
        return mergedIntoId;
    }

    Instant getDueAt() {
        return dueAt;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    int getResolutionRound() {
        return resolutionRound;
    }

    int getReopenCount() {
        return reopenCount;
    }

    IssueLifecycleService.Awaiting toAwaiting() {
        return new IssueLifecycleService.Awaiting(resolutionRound, resolvedAt);
    }

    void startRound(Instant now) {
        resolutionRound++;
        resolvedAt = now;
    }

    /** The team gets the category's full time again. */
    void reopen(Instant now) {
        reopenCount++;
        resolvedAt = null;
        dueAt = now.plus(category.sla());
    }

    void close(ClosureReason reason, Instant now) {
        closureReason = reason;
        closedAt = now;
    }

    long getVersion() {
        return version;
    }

    /** Only {@link IssueLifecycleService} calls this, and it writes the history row. */
    void setStatus(IssueStatus status) {
        this.status = status;
    }

    /** The lifecycle service sets the status that goes with it. */
    void mergeInto(CivicIssue target, Instant now) {
        close(ClosureReason.MERGED, now);
        this.mergedIntoId = target.id;
    }
}
