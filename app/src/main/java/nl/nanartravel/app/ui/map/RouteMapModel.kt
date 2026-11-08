package nl.nanartravel.app.ui.map

import androidx.compose.runtime.Immutable
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.TransitMode

enum class RouteSegmentStyle { RAIL, BUS, WALK, BIKE }

/** One leg of a journey as it is drawn on a map, shared by the Google map and the schematic map. */
@Immutable
data class RouteSegment(
    /** Position of the leg in [Journey.legs]. */
    val legIndex: Int,
    val style: RouteSegmentStyle,
    val points: List<GeoPoint>,
    val minutes: Long,
    /** Halfway along the line, where the travel-time bubble goes. */
    val midpoint: GeoPoint,
)

/**
 * The drawable legs of a journey. Legs without known positions are skipped, and so is a transfer inside
 * one station, which has no length to draw.
 */
fun routeSegments(journey: Journey): List<RouteSegment> =
    journey.legs.mapIndexedNotNull { index, leg ->
        val start = leg.from.location ?: return@mapIndexedNotNull null
        val end = leg.to.location ?: return@mapIndexedNotNull null
        val points = (listOf(start) + leg.path + end).zipWithNext()
            .filter { (a, b) -> a != b }
            .flatMap { (a, b) -> listOf(a, b) }
            .distinct()
        if (points.size < 2) return@mapIndexedNotNull null
        RouteSegment(index, styleOf(leg), points, leg.durationMin, midpointOf(points))
    }

/** Where to send the traveller for a journey as a whole: the stop they have to get to first. */
fun firstStopOf(journey: Journey): GeoPoint? = journey.transitLegs.firstOrNull()?.from?.location

private fun styleOf(leg: JourneyLeg): RouteSegmentStyle = when (leg.mode) {
    TransitMode.INTERCITY, TransitMode.SPRINTER, TransitMode.METRO, TransitMode.TRAM -> RouteSegmentStyle.RAIL
    TransitMode.BUS -> RouteSegmentStyle.BUS
    TransitMode.WALK -> RouteSegmentStyle.WALK
    TransitMode.BIKE -> RouteSegmentStyle.BIKE
}

internal fun midpointOf(points: List<GeoPoint>): GeoPoint {
    val hops = points.zipWithNext { a, b -> a.distanceMetersTo(b) }
    var remaining = hops.sum() / 2
    hops.forEachIndexed { index, length ->
        if (remaining <= length && length > 0) {
            val fraction = remaining / length
            val a = points[index]
            val b = points[index + 1]
            return GeoPoint(a.lat + (b.lat - a.lat) * fraction, a.lng + (b.lng - a.lng) * fraction)
        }
        remaining -= length
    }
    return points.last()
}
