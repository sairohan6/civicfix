package com.civicfix.issue.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

/**
 * How urgent an open issue is, from 0 to 100, and why. See section 9 of DESIGN.md.
 *
 * @param points what each signal added. They are rounded one by one, so their sum can differ from the
 *     total by a hundredth or two.
 */
public record PriorityScore(BigDecimal total, Map<PrioritySignal, BigDecimal> points) {

    /** From this many reporters on, more of them add nothing. */
    private static final double MANY_REPORTERS = 20;

    /**
     * @param safetyWeight from 0 to 1, how dangerous this category is
     * @param age time since the deadline was set, which starts again when an issue is reopened
     */
    public static PriorityScore of(
            int severity, double safetyWeight, long reporters, Duration age, Duration sla) {
        Map<PrioritySignal, Double> values = new EnumMap<>(PrioritySignal.class);
        values.put(PrioritySignal.SEVERITY, (severity - 1) / 3.0);
        values.put(PrioritySignal.SAFETY, safetyWeight);
        // A logarithm: the second reporter adds much more than the tenth, so a crowd cannot take over.
        values.put(PrioritySignal.REPORTERS, Math.log(Math.max(1, reporters)) / Math.log(MANY_REPORTERS));
        values.put(PrioritySignal.AGE, (double) age.toSeconds() / sla.toSeconds());

        double total = 0;
        Map<PrioritySignal, BigDecimal> points = new EnumMap<>(PrioritySignal.class);
        for (var entry : values.entrySet()) {
            double earned = entry.getKey().weight() * Math.clamp(entry.getValue(), 0.0, 1.0);
            points.put(entry.getKey(), round(earned));
            total += earned;
        }
        return new PriorityScore(round(total), points);
    }

    private static BigDecimal round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
