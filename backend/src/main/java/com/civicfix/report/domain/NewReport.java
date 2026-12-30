package com.civicfix.report.domain;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public record NewReport(
        UUID idempotencyKey,
        long categoryId,
        String description,
        double latitude,
        double longitude,
        Float gpsAccuracyM,
        List<byte[]> photos,
        Long joinIssueId,
        Set<Long> seenIssueIds) {

    /** The default would print the citizen's exact location. */
    @Override
    public String toString() {
        return "NewReport[categoryId=" + categoryId + "]";
    }
}
