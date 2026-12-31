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
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A record that someone higher up was told. Rows are written by {@code EscalationRepository.insertIfNew}. */
@Entity
@Immutable
@Table(name = "escalation")
public class Escalation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long issueId;

    /** Which deadline it was about: an issue gets a new one each time it is reopened. */
    @Column(nullable = false)
    private int round;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(nullable = false)
    private int level;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EscalationReason reason;

    @Column(nullable = false)
    private Instant createdAt;

    protected Escalation() {}

    EscalationEntry toEntry() {
        return new EscalationEntry(level, reason, createdAt);
    }
}
