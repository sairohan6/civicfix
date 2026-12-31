package com.civicfix.issue.domain;

import java.util.Collection;
import java.util.Set;

/**
 * What an admin wants to see in the queue. A null means "do not filter by this".
 *
 * @param issueIds from a search in the reports, or null without a search
 */
public record QueueFilter(
        Set<IssueStatus> statuses,
        Long departmentId,
        Long categoryId,
        Integer severity,
        boolean onlyOverdue,
        Collection<Long> issueIds) {}
