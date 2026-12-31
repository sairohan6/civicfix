package com.civicfix.issue.domain;

import java.util.Collection;
import java.util.Map;

/**
 * How many different people reported an issue. The score needs it, but reports already depend on this
 * module, so it cannot ask them directly. The report module plugs in the answer.
 */
public interface ReporterCounts {

    Map<Long, Long> countReporters(Collection<Long> issueIds);
}
