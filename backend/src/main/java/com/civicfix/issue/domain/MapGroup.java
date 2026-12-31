package com.civicfix.issue.domain;

/** How many issues are in one part of the map, and where their middle is. */
public record MapGroup(long count, double latitude, double longitude) {}
