package com.civicfix.workforce.domain;

import com.civicfix.media.domain.ImageKind;
import com.civicfix.media.domain.PhotoAccess;
import com.civicfix.workforce.data.AssignmentRepository;
import org.springframework.stereotype.Component;

/** A worker sees an issue's photos for as long as it is their task. */
@Component
class WorkerPhotoAccess implements PhotoAccess {

    private final AssignmentRepository assignments;

    WorkerPhotoAccess(AssignmentRepository assignments) {
        this.assignments = assignments;
    }

    @Override
    public boolean allows(long userId, long issueId, ImageKind kind) {
        return assignments.existsByIssueIdAndWorkerIdAndEndedAtIsNull(issueId, userId);
    }
}
