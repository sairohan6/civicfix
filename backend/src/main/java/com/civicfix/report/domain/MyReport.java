package com.civicfix.report.domain;

import com.civicfix.issue.domain.IssueSummary;
import java.util.List;

public record MyReport(Report report, IssueSummary issue, List<Long> photoIds) {}
