package com.civicfix.issue.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;

@Entity
@Table(name = "category")
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private Long departmentId;

    @Column(nullable = false)
    private int slaHours;

    @Column(nullable = false, precision = 3, scale = 2)
    private BigDecimal safetyWeight;

    protected Category() {}

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    Long getDepartmentId() {
        return departmentId;
    }

    double safetyWeight() {
        return safetyWeight.doubleValue();
    }

    Duration sla() {
        return Duration.ofHours(slaHours);
    }
}
