package com.civicfix.review.domain;

import com.civicfix.issue.domain.StaffIssue;
import com.civicfix.media.domain.RepairLocation;
import java.util.List;

/**
 * @param mayBeFailedFixOf issues at the same place that were already marked as fixed when this one came in
 * @param newReportsNearby for an issue awaiting confirmation: what came in there since
 * @param escalationLevel the highest level that was told about the current deadline, or null
 * @param repairLocation null without a repair, or if the worker's location was not shared
 */
public record QueueItem(
        StaffIssue issue,
        long reporters,
        String worker,
        List<Long> mayBeFailedFixOf,
        List<Long> newReportsNearby,
        Integer escalationLevel,
        RepairLocation repairLocation) {}
