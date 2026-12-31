package com.civicfix.media.domain;

/**
 * How far from the issue the after-photos were added. Only a hint for the admin: location can be wrong
 * or faked, so nothing is ever refused because of it.
 *
 * @param far even if the phone was off by its full accuracy, the worker was not at the place
 */
public record RepairLocation(int distanceM, int accuracyM, boolean far) {

    /** Generous, because the issue's own pin can also be off. */
    private static final int NEAR_ENOUGH_M = 100;

    public static RepairLocation of(int distanceM, int accuracyM) {
        return new RepairLocation(distanceM, accuracyM, distanceM - accuracyM > NEAR_ENOUGH_M);
    }
}
