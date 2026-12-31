package com.civicfix.report.domain;

import java.util.stream.IntStream;
import org.locationtech.jts.geom.Point;

/**
 * Divides the earth into squares of about 550 metres and names each by a number, so a place can be locked.
 * A place gets every square within reach. If two places are within reach of each other, each has the square
 * the other one stands in, so they always share one.
 */
final class MapSquares {

    /** The largest duplicate radius a category may have. The database enforces the same limit. */
    static final int REACH_M = 500;

    private static final double SIZE = 0.005;
    private static final int ROWS = 36_000;
    private static final int COLUMNS = 72_000;

    /** One degree of latitude, rounded down so that the reach is never too short. */
    private static final double METRES_PER_DEGREE = 110_000;

    private MapSquares() {}

    /** Smallest first. Everyone locks in this order, so two people can never wait for each other. */
    static long[] around(long categoryId, Point place) {
        double up = REACH_M / METRES_PER_DEGREE;
        // Degrees of longitude get narrower towards the poles. Nobody reports potholes beyond 89 degrees.
        double sideways = up / Math.cos(Math.toRadians(Math.min(89, Math.abs(place.getY()) + up)));
        return IntStream.rangeClosed(square(place.getY() - up + 90), square(place.getY() + up + 90)).boxed()
                .flatMapToLong(row -> IntStream
                        .rangeClosed(square(place.getX() - sideways + 180), square(place.getX() + sideways + 180))
                        .map(column -> Math.floorMod(column, COLUMNS)) // the map ends where it begins
                        .mapToLong(column -> (categoryId * (ROWS + 2) + row + 1) * COLUMNS + column))
                .sorted().toArray();
    }

    private static int square(double degrees) {
        return (int) Math.floor(degrees / SIZE);
    }
}
