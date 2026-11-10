package nl.nanartravel.app.alerts

import kotlin.math.cos
import kotlin.math.sqrt
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.JourneyLeg

/** Where a position lies against a line: how far off it, how far along it, and how long the line is. All in meters. */
data class LinePosition(val offLineMeters: Double, val alongMeters: Double, val lengthMeters: Double) {
    val fraction: Double get() = if (lengthMeters <= 0.0) 0.0 else (alongMeters / lengthMeters).coerceIn(0.0, 1.0)
}

/** Pure geometry for a trip in progress. Flat-earth maths around the position, exact enough for a city or a train line. */
object TripGeometry {
    private const val METERS_PER_DEGREE = 111_320.0

    /** The line a leg follows over the ground: its track if known, else its stops, else straight from end to end. */
    fun lineOf(leg: JourneyLeg): List<GeoPoint> {
        if (leg.shape.size >= 2) return leg.shape
        if (leg.path.size >= 2) return leg.path
        val from = leg.from.location ?: return emptyList()
        val to = leg.to.location ?: return emptyList()
        return listOf(from, to)
    }

    /**
     * How far off [leg]'s line a position may be and still be on it. A real track is followed closely; straight lines
     * between stops (or a walk drawn end to end) can be far from the rails or streets, more so the longer they are.
     */
    fun toleranceMeters(leg: JourneyLeg, lengthMeters: Double): Double =
        if (leg.shape.size >= 2) 300.0 else (lengthMeters * 0.25).coerceIn(600.0, 2_000.0)

    /** Projects [point] onto [line], or null for a line of fewer than two points. */
    fun project(point: GeoPoint, line: List<GeoPoint>): LinePosition? {
        if (line.size < 2) return null
        val scaleX = METERS_PER_DEGREE * cos(Math.toRadians(point.lat))
        fun x(p: GeoPoint) = (p.lng - point.lng) * scaleX
        fun y(p: GeoPoint) = (p.lat - point.lat) * METERS_PER_DEGREE
        var walked = 0.0
        var best = Double.MAX_VALUE
        var bestAlong = 0.0
        for (i in 0 until line.size - 1) {
            val ax = x(line[i]); val ay = y(line[i])
            val bx = x(line[i + 1]); val by = y(line[i + 1])
            val dx = bx - ax; val dy = by - ay
            val length = sqrt(dx * dx + dy * dy)
            // The traveller sits at the origin, so the nearest point solves for t along a to b.
            val t = if (length == 0.0) 0.0 else ((-ax * dx - ay * dy) / (length * length)).coerceIn(0.0, 1.0)
            val px = ax + t * dx; val py = ay + t * dy
            val distance = sqrt(px * px + py * py)
            if (distance < best) {
                best = distance
                bestAlong = walked + t * length
            }
            walked += length
        }
        return LinePosition(best, bestAlong, walked)
    }
}
