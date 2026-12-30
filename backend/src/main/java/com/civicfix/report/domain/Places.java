package com.civicfix.report.domain;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;

/** The one place that turns a latitude and longitude into a point, which is longitude first. */
final class Places {

    private static final GeometryFactory WGS84 = new GeometryFactory(new PrecisionModel(), 4326);

    private Places() {}

    static Point of(double latitude, double longitude) {
        return WGS84.createPoint(new Coordinate(longitude, latitude));
    }
}
