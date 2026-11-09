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

/** Maps a [Journey]'s walking/cycling access & transfer legs into Google Maps `LatLng` polylines. */
fun walkingPolylinesOf(journey: Journey): List<List<com.google.android.gms.maps.model.LatLng>> =
    routeSegments(journey)
        .filter { it.style == RouteSegmentStyle.WALK || it.style == RouteSegmentStyle.BIKE }
        .map { seg -> seg.points.map { com.google.android.gms.maps.model.LatLng(it.lat, it.lng) } }

/** Maps a [Journey]'s train/bus/tram/metro legs into Google Maps `LatLng` polylines. */
fun transitPolylinesOf(journey: Journey): List<List<com.google.android.gms.maps.model.LatLng>> =
    routeSegments(journey)
        .filter { it.style == RouteSegmentStyle.RAIL || it.style == RouteSegmentStyle.BUS }
        .map { seg -> seg.points.map { com.google.android.gms.maps.model.LatLng(it.lat, it.lng) } }

/**
 * Interpolates a simulated vehicle along the active or primary transit leg of [journey] at [fraction]
 * (`0f`..`1f`), returning its current position, next lookahead position, and auto-calculated compass
 * bearing (`SphericalUtil.computeHeading`) so 3D camera chase and `flat = true` marker rotation can be
 * previewed even before departure or without live GPS.
 */
fun interpolateVehicleAlongJourney(
    journey: Journey,
    fraction: Float,
    focusedLegIndex: Int? = null,
): LiveVehicleMarker? {
    val segments = routeSegments(journey)
    val seg = segments.firstOrNull { it.legIndex == focusedLegIndex && (it.style == RouteSegmentStyle.RAIL || it.style == RouteSegmentStyle.BUS) }
        ?: segments.firstOrNull { it.style == RouteSegmentStyle.RAIL || it.style == RouteSegmentStyle.BUS }
        ?: segments.firstOrNull()
        ?: return null
    val clamped = fraction.coerceIn(0f, 1f).toDouble()
    val pos = pointAlong(seg.points, clamped)
    val nextPos = pointAlong(seg.points, (clamped + 0.04).coerceAtMost(1.0))
    val bearing = if (pos != nextPos) computeCompassBearing(pos, nextPos) else headingAlongPath(seg.points, pos)
    val leg = journey.legs.getOrNull(seg.legIndex)
    return LiveVehicleMarker(position = pos, bearing = bearing, lineName = leg?.lineName)
}

/** Where to send the traveller for a journey as a whole: the stop they have to get to first. */
fun firstStopOf(journey: Journey): GeoPoint? = journey.transitLegs.firstOrNull()?.from?.location

/**
 * Progress (0..1) of [leg] at [now] while it is underway, or null before departure / after arrival.
 * Used to place the live dot on the timeline rail and along the map path.
 */
fun legProgressAt(leg: JourneyLeg, now: java.time.LocalDateTime): Float? {
    if (now.isBefore(leg.actualDeparture) || now.isAfter(leg.actualArrival)) return null
    val totalSec = java.time.Duration.between(leg.actualDeparture, leg.actualArrival).seconds.coerceAtLeast(1)
    val elapsedSec = java.time.Duration.between(leg.actualDeparture, now).seconds.coerceIn(0, totalSec)
    return (elapsedSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
}

enum class MapViewMode { OVERVIEW_2D, CHASE_3D }

/** Live position and compass bearing (`0f`..`360f`, clockwise from true North) of a transit vehicle. */
@Immutable
data class LiveVehicleMarker(
    val position: GeoPoint,
    val bearing: Float = 0f,
    val lineName: String? = null,
)

/**
 * Calculates the compass bearing (`0f`..`360f`, clockwise from North) from [from] to [to] using
 * `SphericalUtil.computeHeading`, normalized to `[0, 360)`.
 */
fun computeCompassBearing(from: GeoPoint, to: GeoPoint): Float {
    if (from == to) return 0f
    return TransitMapUtils.calculateBearing(
        com.google.android.gms.maps.model.LatLng(from.lat, from.lng),
        com.google.android.gms.maps.model.LatLng(to.lat, to.lng),
    )
}

/**
 * Live vehicle markers on a [journey] at [now]: uses the real GPS position and heading from [vehicles]
 * (or [vehicleHeadings]), falling back to `SphericalUtil.computeHeading(currentPoint, nextPoint)` along
 * the leg path when the API does not supply a live heading.
 */
fun liveVehiclesOf(
    journey: Journey,
    now: java.time.LocalDateTime,
    vehicles: Map<String, GeoPoint> = emptyMap(),
    vehicleHeadings: Map<String, Float> = emptyMap(),
): List<LiveVehicleMarker> = journey.legs.mapNotNull { leg ->
    if (!leg.isTransit) return@mapNotNull null
    val start = leg.from.location
    val end = leg.to.location
    val points = if (start != null && end != null) (listOf(start) + leg.path + end).distinct() else emptyList()
    val livePos = leg.trainNumber?.let { vehicles[it] }
    if (livePos != null) {
        val explicitHeading = leg.trainNumber.let { vehicleHeadings[it] }
        val fallbackBearing = if (points.size >= 2) headingAlongPath(points, livePos) else 0f
        return@mapNotNull LiveVehicleMarker(
            position = livePos,
            bearing = explicitHeading?.let { ((it % 360f) + 360f) % 360f } ?: fallbackBearing,
            lineName = leg.lineName,
        )
    }
    val progress = legProgressAt(leg, now) ?: return@mapNotNull null
    if (points.size < 2) return@mapNotNull null
    val pos = pointAlong(points, progress.toDouble())
    val nextPos = pointAlong(points, (progress + 0.05f).toDouble().coerceAtMost(1.0))
    val bearing = if (pos != nextPos) computeCompassBearing(pos, nextPos) else headingAlongPath(points, pos)
    LiveVehicleMarker(position = pos, bearing = bearing, lineName = leg.lineName)
}

internal fun headingAlongPath(points: List<GeoPoint>, at: GeoPoint): Float {
    if (points.size < 2) return 0f
    val bestIdx = (0 until points.lastIndex).minByOrNull { idx ->
        at.distanceMetersTo(points[idx]) + at.distanceMetersTo(points[idx + 1]) -
            points[idx].distanceMetersTo(points[idx + 1])
    } ?: 0
    return computeCompassBearing(points[bestIdx], points[bestIdx + 1])
}

/**
 * Live vehicle positions on a [journey] at [now]: uses the real GPS position from [vehicles] (by train
 * number) when available, otherwise interpolates along any transit leg currently underway.
 */
fun livePositionsOf(
    journey: Journey,
    now: java.time.LocalDateTime,
    vehicles: Map<String, GeoPoint> = emptyMap(),
): List<GeoPoint> = liveVehiclesOf(journey, now, vehicles).map { it.position }

private fun styleOf(leg: JourneyLeg): RouteSegmentStyle = when (leg.mode) {
    TransitMode.INTERCITY, TransitMode.SPRINTER, TransitMode.METRO, TransitMode.TRAM -> RouteSegmentStyle.RAIL
    TransitMode.BUS -> RouteSegmentStyle.BUS
    TransitMode.WALK -> RouteSegmentStyle.WALK
    TransitMode.BIKE -> RouteSegmentStyle.BIKE
}

internal fun midpointOf(points: List<GeoPoint>): GeoPoint = pointAlong(points, 0.5)

internal fun pointAlong(points: List<GeoPoint>, fraction: Double): GeoPoint {
    val hops = points.zipWithNext { a, b -> a.distanceMetersTo(b) }
    var remaining = hops.sum() * fraction.coerceIn(0.0, 1.0)
    hops.forEachIndexed { index, length ->
        if (remaining <= length && length > 0) {
            val f = remaining / length
            val a = points[index]
            val b = points[index + 1]
            return GeoPoint(a.lat + (b.lat - a.lat) * f, a.lng + (b.lng - a.lng) * f)
        }
        remaining -= length
    }
    return points.last()
}

/** Returns the prefix of [points] up to [fraction] (0..1) of its total distance, for route draw-in. */
internal fun trimPoints(points: List<GeoPoint>, fraction: Float): List<GeoPoint> {
    if (points.size < 2 || fraction >= 0.999f) return points
    if (fraction <= 0.001f) return listOf(points.first(), points.first())
    val hops = points.zipWithNext { a, b -> a.distanceMetersTo(b) }
    var remaining = hops.sum() * fraction.toDouble().coerceIn(0.0, 1.0)
    val result = mutableListOf(points.first())
    hops.forEachIndexed { index, length ->
        if (remaining <= length && length > 0) {
            val f = remaining / length
            val a = points[index]
            val b = points[index + 1]
            result += GeoPoint(a.lat + (b.lat - a.lat) * f, a.lng + (b.lng - a.lng) * f)
            return result
        }
        result += points[index + 1]
        remaining -= length
    }
    return result
}
