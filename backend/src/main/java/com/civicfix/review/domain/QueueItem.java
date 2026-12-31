package com.civicfix.review.domain;

import com.civicfix.issue.domain.AdminIssue;

public record QueueItem(AdminIssue issue, long reporters, String worker) {}
