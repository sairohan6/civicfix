package com.civicfix.issue.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PriorityScoreTest {

    private static final Duration SLA = Duration.ofHours(72);

    @Test
    void theExampleInTheDesignDocument() {
        PriorityScore score = PriorityScore.of(3, 0.8, 5, Duration.ofHours(36), SLA);

        assertThat(score.total().setScale(1, RoundingMode.HALF_UP)).isEqualTo("64.1");
        assertThat(oneDecimal(score, PrioritySignal.SEVERITY)).isEqualTo("23.3");
        assertThat(oneDecimal(score, PrioritySignal.SAFETY)).isEqualTo("20.0");
        assertThat(oneDecimal(score, PrioritySignal.REPORTERS)).isEqualTo("10.7");
        assertThat(oneDecimal(score, PrioritySignal.AGE)).isEqualTo("10.0");
    }

    @Test
    void itGoesFromZeroToAHundred() {
        assertThat(PriorityScore.of(1, 0, 1, Duration.ZERO, SLA).total()).isEqualByComparingTo("0");
        assertThat(PriorityScore.of(4, 1, 20, SLA, SLA).total()).isEqualByComparingTo("100");
        assertThat(Stream.of(PrioritySignal.values()).mapToInt(PrioritySignal::weight).sum()).isEqualTo(100);
    }

    @ParameterizedTest(name = "severity {0} gives {1}")
    @CsvSource({"1,0", "2,11.67", "3,23.33", "4,35"})
    void severity(int severity, BigDecimal points) {
        assertThat(PriorityScore.of(severity, 0, 1, Duration.ZERO, SLA).total()).isEqualByComparingTo(points);
    }

    @ParameterizedTest(name = "{0} reporters give {1}")
    @CsvSource({"0,0", "1,0", "2,4.63", "5,10.74", "10,15.37", "20,20", "1000,20"})
    void reporters(long reporters, BigDecimal points) {
        assertThat(PriorityScore.of(1, 0, reporters, Duration.ZERO, SLA).total()).isEqualByComparingTo(points);
    }

    @ParameterizedTest(name = "after {0} of 72 hours: {1}")
    @CsvSource({"-5,0", "0,0", "18,5", "72,20", "500,20"})
    void age(long hours, BigDecimal points) {
        assertThat(PriorityScore.of(1, 0, 1, Duration.ofHours(hours), SLA).total()).isEqualByComparingTo(points);
    }

    private static String oneDecimal(PriorityScore score, PrioritySignal signal) {
        return score.points().get(signal).setScale(1, RoundingMode.HALF_UP).toString();
    }
}
