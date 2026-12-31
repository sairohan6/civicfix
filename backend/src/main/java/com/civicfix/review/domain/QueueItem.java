package com.civicfix.review.domain;

import com.civicfix.issue.domain.StaffIssue;
import java.util.List;

/**
 * @param mayBeFailedFixOf issues at the same place that were already marked as fixed when this one came in
 * @param newReportsNearby for an issue awaiting confirmation: what came in there since
 */
public record QueueItem(
        StaffIssue issue, long reporters, String worker, List<Long> mayBeFailedFixOf, List<Long> newReportsNearby) {}
