package com.civicfix.issue.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** The stored score with its reasons, for the team. */
public record PriorityView(BigDecimal score, List<Part> parts) {

    public record Part(PrioritySignal signal, BigDecimal points, int max) {}

    static PriorityView of(BigDecimal score, Map<PrioritySignal, BigDecimal> points) {
        return new PriorityView(score, Stream.of(PrioritySignal.values())
                .map(s -> new Part(s, points.getOrDefault(s, BigDecimal.ZERO), s.weight())).toList());
    }
}
