package com.civicfix.verification.domain;

import java.time.Instant;
import java.util.List;

/** For admins and the worker. It does not say who disputed. */
public record Dispute(int round, String comment, Instant createdAt, List<Long> photoIds) {}
