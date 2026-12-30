package com.civicfix.report.domain;

import com.civicfix.common.errors.ConflictException;
import java.util.List;
import java.util.Map;

/** Becomes a 409 that carries the candidates, so the citizen can choose between them. */
public class PossibleDuplicateException extends ConflictException {

    public PossibleDuplicateException(List<NearbyIssue> candidates) {
        super("Someone has already reported a problem here. Is it the same one?", Map.of("candidates", candidates));
    }
}
