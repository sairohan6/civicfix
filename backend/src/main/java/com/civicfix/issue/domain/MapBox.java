package com.civicfix.issue.domain;

import com.civicfix.common.errors.InvalidFieldException;

public record MapBox(double west, double south, double east, double north) {

    /** Parses "west,south,east,north" in degrees, the order map libraries use. */
    public static MapBox parse(String text) {
        String[] parts = text.split(",", -1);
        if (parts.length == 4) {
            try {
                MapBox box = new MapBox(
                        Double.parseDouble(parts[0]), Double.parseDouble(parts[1]),
                        Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
                if (box.isValid()) {
                    return box;
                }
            } catch (NumberFormatException e) {
                // Same answer as for numbers out of range.
            }
        }
        throw new InvalidFieldException("bbox", "Use west,south,east,north in degrees.");
    }

    private boolean isValid() {
        // Written so that NaN fails too.
        return west >= -180 && east <= 180 && west < east && south >= -90 && north <= 90 && south < north;
    }
}
