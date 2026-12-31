package com.civicfix.workforce.domain;

/** A task was given out or taken away. Either worker can be null. */
public record TaskChanged(long issueId, Long workerId, Long previousWorkerId) {}
