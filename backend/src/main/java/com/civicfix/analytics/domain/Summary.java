package com.civicfix.analytics.domain;

import java.util.List;

/**
 * @param verifiedRate null while fewer than {@code minimumSample} issues are closed
 * @param medianHours from the first report to the repair that the reporters confirmed; null while fewer
 *     than {@code minimumSample} issues are closed as verified
 */
public record Summary(
        Counts totals,
        Double verifiedRate,
        Double medianHours,
        int minimumSample,
        List<Group> categories,
        List<Group> departments) {

    public record Group(long id, String name, Counts counts) {}
}
