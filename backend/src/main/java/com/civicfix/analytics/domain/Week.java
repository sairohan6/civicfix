package com.civicfix.analytics.domain;

import java.time.LocalDate;

/** @param start a Monday, in UTC */
public record Week(LocalDate start, long reported, long verified, long unverified) {}
