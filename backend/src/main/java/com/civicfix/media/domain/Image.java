package com.civicfix.media.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "image")
public class Image {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long issueId;

    private Long reportId;

    @Column(nullable = false, updatable = false)
    private Long uploadedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ImageKind kind;

    @Column(nullable = false, updatable = false)
    private String storageKey;

    /** Private until a department admin approves it. */
    @Column(name = "is_public", nullable = false)
    private boolean publiclyVisible = false;

    /** For after-photos and dispute photos: the attempt they belong to. */
    @Column(updatable = false)
    private Integer resolutionRound;

    /** For after-photos: see {@link RepairLocation}. Null if the location was not shared. */
    @Column(name = "sent_from_m", updatable = false)
    private Integer sentFromM;

    @Column(name = "sent_from_accuracy_m", updatable = false)
    private Integer sentFromAccuracyM;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected Image() {}

    static Image ofReport(Long issueId, Long reportId, Long uploadedBy, String storageKey, Instant createdAt) {
        Image image = new Image();
        image.issueId = issueId;
        image.reportId = reportId;
        image.uploadedBy = uploadedBy;
        image.kind = ImageKind.REPORT;
        image.storageKey = storageKey;
        image.createdAt = createdAt;
        return image;
    }

    static Image ofRound(
            Long issueId, Long uploadedBy, ImageKind kind, int round, String storageKey, Instant createdAt) {
        Image image = ofReport(issueId, null, uploadedBy, storageKey, createdAt);
        image.kind = kind;
        image.resolutionRound = round;
        return image;
    }

    static Image ofRepair(
            Long issueId, Long workerId, int round, String storageKey, RepairLocation location, Instant createdAt) {
        Image image = ofRound(issueId, workerId, ImageKind.AFTER, round, storageKey, createdAt);
        if (location != null) {
            image.sentFromM = location.distanceM();
            image.sentFromAccuracyM = location.accuracyM();
        }
        return image;
    }

    RepairLocation getRepairLocation() {
        return sentFromM == null ? null : RepairLocation.of(sentFromM, sentFromAccuracyM);
    }

    ImageKind getKind() {
        return kind;
    }

    Integer getResolutionRound() {
        return resolutionRound;
    }

    public Long getId() {
        return id;
    }

    public Long getReportId() {
        return reportId;
    }

    Long getIssueId() {
        return issueId;
    }

    Long getUploadedBy() {
        return uploadedBy;
    }

    boolean isPubliclyVisible() {
        return publiclyVisible;
    }

    void setPubliclyVisible(boolean visible) {
        this.publiclyVisible = visible;
    }

    String getStorageKey() {
        return storageKey;
    }
}
