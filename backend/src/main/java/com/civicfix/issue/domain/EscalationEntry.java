package com.civicfix.issue.domain;

import java.time.Instant;

/** @param level 1 for the department admin, 2 for the super admin */
public record EscalationEntry(int level, EscalationReason reason, Instant at) {}
