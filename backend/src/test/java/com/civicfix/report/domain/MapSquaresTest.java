package com.civicfix.report.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class MapSquaresTest {

    private static Set<Long> squares(long category, double latitude, double longitude) {
        return Arrays.stream(MapSquares.around(category, Places.of(latitude, longitude))).boxed()
                .collect(Collectors.toSet());
    }

    @Test
    void placesWithinReachAlwaysShareASquare() {
        Random random = new Random(7);
        for (int i = 0; i < 20_000; i++) {
            double latitude = random.nextDouble(-85, 85);
            double longitude = random.nextDouble(-180, 180);
            double angle = random.nextDouble(2 * Math.PI);
            double metres = random.nextDouble(499);
            double otherLatitude = latitude + metres * Math.sin(angle) / 111_700;
            double otherLongitude = longitude
                    + metres * Math.cos(angle) / (111_700 * Math.cos(Math.toRadians(latitude)));
            assertThat(squares(1, latitude, longitude))
                    .as("%s %s and %s %s", latitude, longitude, otherLatitude, otherLongitude)
                    .containsAnyElementsOf(squares(1, otherLatitude, otherLongitude));
        }
    }

    @Test
    void theEdgeOfTheMapIsNoGap() {
        assertThat(squares(1, 0, 179.9999)).containsAnyElementsOf(squares(1, 0, -179.9999));
    }

    @Test
    void farPlacesAndOtherCategoriesShareNone() {
        assertThat(squares(1, 17.45, 78.45)).doesNotContainAnyElementsOf(squares(1, 17.47, 78.45))
                .doesNotContainAnyElementsOf(squares(2, 17.45, 78.45));
    }

    @Test
    void theOrderIsFixedAndTheNumberOfLocksSmall() {
        long[] squares = MapSquares.around(3, Places.of(17.45, 78.45));
        assertThat(squares).isSorted().doesNotHaveDuplicates();
        assertThat(squares.length).isBetween(4, 9);
    }
}
