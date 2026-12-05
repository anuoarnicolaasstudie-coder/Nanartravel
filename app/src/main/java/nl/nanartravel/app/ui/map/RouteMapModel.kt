package nl.nanartravel.app.ui.map

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.tan
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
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
        // The real track when it is known, else straight lines from stop to stop.
        val points = leg.shape.takeIf { it.size >= 2 } ?: (listOf(start) + leg.path + end).zipWithNext()
            .filter { (a, b) -> a != b }
            .flatMap { (a, b) -> listOf(a, b) }
            .distinct()
        if (points.size < 2) return@mapIndexedNotNull null
        RouteSegment(index, styleOf(leg), points, leg.durationMin, midpointOf(points))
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
    val legIndex: Int? = null,
    val mode: TransitMode? = null,
    val operator: Operator? = null,
    val brandColor: Long? = null,
    val operatorName: String? = null,
    val trainType: String? = null,
)

/** Center coordinate and Web Mercator zoom level fitted for a route or leg viewport. */
@Immutable
data class OverviewCamera(
    val center: GeoPoint,
    val zoom: Float,
)

/** Computes a Web Mercator center and zoom fitting [points] into a [widthPx]x[heightPx] viewport. */
fun overviewCameraFor(
    points: List<GeoPoint>,
    widthPx: Int,
    heightPx: Int,
    paddingPx: Int,
    density: Float,
): OverviewCamera {
    if (points.isEmpty()) return OverviewCamera(GeoPoint(52.1326, 5.2913), 7.5f)
    val minLat = points.minOf { it.lat.coerceIn(-85.0511, 85.0511) }
    val maxLat = points.maxOf { it.lat.coerceIn(-85.0511, 85.0511) }
    val minLng = points.minOf { it.lng }
    val maxLng = points.maxOf { it.lng }
    val minY = mercatorY(minLat)
    val maxY = mercatorY(maxLat)
    val latFraction = ((maxY - minY) / (2.0 * PI)).coerceAtLeast(0.0)
    val lngFraction = ((maxLng - minLng) / 360.0).coerceAtLeast(0.0)
    val midY = (minY + maxY) / 2.0
    val centerLat = Math.toDegrees(2.0 * atan(exp(midY)) - PI / 2.0)
    val centerLng = (minLng + maxLng) / 2.0
    if (latFraction < 1e-7 && lngFraction < 1e-7) {
        return OverviewCamera(GeoPoint(centerLat, centerLng), 15.5f)
    }
    val worldPx = 256.0 * density.coerceAtLeast(1f)
    val safePad = minOf(paddingPx.coerceAtLeast(0), widthPx.coerceAtLeast(0) / 3, heightPx.coerceAtLeast(0) / 3)
    val usableW = (widthPx - 2 * safePad).coerceAtLeast(1)
    val usableH = (heightPx - 2 * safePad).coerceAtLeast(1)
    val latZoom = if (latFraction > 1e-7) ln(usableH / (worldPx * latFraction)) / ln(2.0) else 17.0
    val lngZoom = if (lngFraction > 1e-7) ln(usableW / (worldPx * lngFraction)) / ln(2.0) else 17.0
    return OverviewCamera(GeoPoint(centerLat, centerLng), min(latZoom, lngZoom).toFloat().coerceIn(3f, 17f))
}

private fun mercatorY(lat: Double): Double = ln(tan(PI / 4.0 + Math.toRadians(lat) / 2.0))

/** One train as the live feed reports it. [heading] is null when the feed leaves it out. */
@Immutable
data class VehicleFix(val position: GeoPoint, val heading: Float? = null)

/**
 * The vehicles of [journey] at [now], from one answer of the live feed. A train shows at its reported position, any
 * other ride only while it is underway, along its path. Nothing is shown for a ride that is not running.
 */
fun liveVehiclesOf(journey: Journey, now: java.time.LocalDateTime, fixes: Map<String, VehicleFix>): List<LiveVehicleMarker> =
    liveVehiclesOf(
        journey = journey,
        now = now,
        vehicles = fixes.mapValues { it.value.position },
        vehicleHeadings = fixes.mapNotNull { (number, fix) -> fix.heading?.let { number to it } }.toMap(),
    )

/** True when [journey] has a train the live feed can know about, and [now] is close enough to it to ask. */
fun tracksLiveTrains(journey: Journey, now: java.time.LocalDateTime): Boolean =
    journey.legs.any { it.trainNumber != null } &&
        !now.isBefore(journey.departure.minusMinutes(LIVE_TRACKING_LEAD_MINUTES)) &&
        !now.isAfter(journey.arrival)

private const val LIVE_TRACKING_LEAD_MINUTES = 30L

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
): List<LiveVehicleMarker> = journey.legs.mapIndexedNotNull { index, leg ->
    if (!leg.isTransit) return@mapIndexedNotNull null
    val start = leg.from.location
    val end = leg.to.location
    val points = leg.shape.takeIf { it.size >= 2 }
        ?: if (start != null && end != null) (listOf(start) + leg.path + end).distinct() else emptyList()
    val livePos = leg.trainNumber?.let { vehicles[it] }
    if (livePos != null) {
        val explicitHeading = leg.trainNumber.let { vehicleHeadings[it] }
        val fallbackBearing = if (points.size >= 2) headingAlongPath(points, livePos) else 0f
        return@mapIndexedNotNull LiveVehicleMarker(
            position = livePos,
            bearing = explicitHeading?.let { ((it % 360f) + 360f) % 360f } ?: fallbackBearing,
            lineName = leg.lineName,
            legIndex = index,
            mode = leg.mode,
            operator = leg.operator,
            brandColor = leg.brandColor,
            operatorName = leg.operatorName,
            trainType = leg.trainType,
        )
    }
    val progress = legProgressAt(leg, now) ?: return@mapIndexedNotNull null
    if (points.size < 2) return@mapIndexedNotNull null
    val pos = pointAlong(points, progress.toDouble())
    val nextPos = pointAlong(points, (progress + 0.05f).toDouble().coerceAtMost(1.0))
    val bearing = if (pos != nextPos) computeCompassBearing(pos, nextPos) else headingAlongPath(points, pos)
    LiveVehicleMarker(
        position = pos,
        bearing = bearing,
        lineName = leg.lineName,
        legIndex = index,
        mode = leg.mode,
        operator = leg.operator,
        brandColor = leg.brandColor,
        operatorName = leg.operatorName,
        trainType = leg.trainType,
    )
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

enum class RouteStopKind { ORIGIN, TRANSFER, DESTINATION }

/** A key stop marker along a route (origin, transfer junction, or destination). */
@Immutable
data class RouteStopMarker(
    val position: GeoPoint,
    val kind: RouteStopKind,
    val style: RouteSegmentStyle,
    val legIndex: Int,
)

private const val DUPLICATE_STOP_METERS = 5.0

/**
 * Extracts clean origin, transfer, and destination markers from drawable [segments], deduplicating
 * coincident transfer nodes so markers never stack on top of each other.
 */
internal fun routeStopMarkers(segments: List<RouteSegment>): List<RouteStopMarker> {
    val drawable = segments.filter { it.points.isNotEmpty() }
    if (drawable.isEmpty()) return emptyList()
    val first = drawable.first()
    val last = drawable.last()
    val originPos = first.points.first()
    val destPos = last.points.last()
    val transfers = mutableListOf<RouteStopMarker>()
    drawable.zipWithNext { _, next ->
        val pos = next.points.first()
        val tooCloseToEnds = pos.distanceMetersTo(originPos) < DUPLICATE_STOP_METERS ||
            pos.distanceMetersTo(destPos) < DUPLICATE_STOP_METERS
        val tooCloseToExisting = transfers.any { it.position.distanceMetersTo(pos) < DUPLICATE_STOP_METERS }
        if (!tooCloseToEnds && !tooCloseToExisting) {
            transfers += RouteStopMarker(
                position = pos,
                kind = RouteStopKind.TRANSFER,
                style = next.style,
                legIndex = next.legIndex,
            )
        }
    }
    val markers = ArrayList<RouteStopMarker>(transfers.size + 2)
    markers += RouteStopMarker(originPos, RouteStopKind.ORIGIN, first.style, first.legIndex)
    markers += transfers
    if (originPos.distanceMetersTo(destPos) >= 1.0 || drawable.size > 1) {
        markers += RouteStopMarker(destPos, RouteStopKind.DESTINATION, last.style, last.legIndex)
    }
    return markers
}

/** Resolves the points to frame in 2D overview mode for the active leg focus (or whole journey). */
internal fun overviewTargetPoints(
    segments: List<RouteSegment>,
    focusedLegIndex: Int?,
    focusedPoint: GeoPoint?,
): List<GeoPoint> {
    val focused = if (focusedLegIndex != null) {
        segments.filter { it.legIndex == focusedLegIndex }.flatMap { it.points }
    } else {
        emptyList()
    }
    return when {
        focused.isNotEmpty() -> focused
        focusedLegIndex != null && focusedPoint != null -> listOf(focusedPoint)
        else -> segments.flatMap { it.points }
    }
}

/** Geographic bounding box used to project and smoothly animate schematic map focus changes. */
@Immutable
internal data class GeoBounds(
    val minLat: Double,
    val maxLat: Double,
    val minLng: Double,
    val maxLng: Double,
)

internal fun geoBoundsOf(points: List<GeoPoint>): GeoBounds? {
    if (points.isEmpty()) return null
    var minLat = Double.POSITIVE_INFINITY
    var maxLat = Double.NEGATIVE_INFINITY
    var minLng = Double.POSITIVE_INFINITY
    var maxLng = Double.NEGATIVE_INFINITY
    for (p in points) {
        if (p.lat < minLat) minLat = p.lat
        if (p.lat > maxLat) maxLat = p.lat
        if (p.lng < minLng) minLng = p.lng
        if (p.lng > maxLng) maxLng = p.lng
    }
    return GeoBounds(minLat, maxLat, minLng, maxLng)
}

internal fun lerpGeoBounds(from: GeoBounds, to: GeoBounds, fraction: Float): GeoBounds {
    val f = fraction.coerceIn(0f, 1f).toDouble()
    return GeoBounds(
        minLat = from.minLat + (to.minLat - from.minLat) * f,
        maxLat = from.maxLat + (to.maxLat - from.maxLat) * f,
        minLng = from.minLng + (to.minLng - from.minLng) * f,
        maxLng = from.maxLng + (to.maxLng - from.maxLng) * f,
    )
}
