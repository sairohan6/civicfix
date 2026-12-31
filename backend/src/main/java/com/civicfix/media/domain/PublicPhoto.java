package com.civicfix.media.domain;

/** The round is null for photos that came with a report. */
public record PublicPhoto(long id, ImageKind kind, Integer round) {}
