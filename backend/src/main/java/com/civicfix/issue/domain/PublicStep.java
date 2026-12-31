package com.civicfix.issue.domain;

import java.time.Instant;

/** A status and when the issue got it. Notes stay private, because people write them freely. */
public record PublicStep(IssueStatus status, Instant at) {}
