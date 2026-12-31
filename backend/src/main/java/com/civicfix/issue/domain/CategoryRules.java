package com.civicfix.issue.domain;

import java.math.BigDecimal;

/**
 * Everything a super admin can set on a category.
 *
 * @param duplicateRadiusM how near a report must be to count as possibly the same problem
 * @param slaHours the time allowed to fix it
 * @param safetyWeight 0 is harmless, 1 is dangerous. Part of the priority score.
 */
public record CategoryRules(
        String name, long departmentId, int duplicateRadiusM, int slaHours, BigDecimal safetyWeight) {}
