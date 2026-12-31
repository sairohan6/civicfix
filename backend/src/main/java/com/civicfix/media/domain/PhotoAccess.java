package com.civicfix.media.domain;

/**
 * Lets other modules say who may see a private photo. Reports and tasks know their people, and both
 * already depend on this module, so it cannot ask them directly. One yes is enough.
 */
public interface PhotoAccess {

    boolean allows(long userId, long issueId, ImageKind kind);
}
