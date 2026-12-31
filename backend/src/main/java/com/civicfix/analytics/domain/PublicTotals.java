package com.civicfix.analytics.domain;

/** For the start page, all departments together. The rate is null while too few issues are closed. */
public record PublicTotals(long open, long awaiting, long verified, long unverified, Double verifiedRate) {}
