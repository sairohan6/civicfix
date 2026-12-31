package com.civicfix.workforce.domain;

import com.civicfix.issue.domain.StaffIssue;
import com.civicfix.verification.domain.Dispute;
import java.time.Instant;
import java.util.List;

/** What the worker needs on site. Earlier disputes show why a repair was not accepted. */
public record TaskDetails(StaffIssue issue, List<TaskReport> reports, List<Dispute> disputes) {

    public record TaskReport(long id, String description, Instant createdAt, List<Long> photoIds) {}
}
