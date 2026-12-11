package nl.nanartravel.app.data.model

import androidx.compose.runtime.Immutable
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** Compares station names across sources, which write "Station Alphen a/d Rijn" in different ways. */
internal fun String.stationNameKey(): String =
    lowercase().removePrefix("station ").replace("a/d", "aan den").filter { it.isLetterOrDigit() }

/** A train station or bus stop in the mock network. */
@Immutable
data class Station(
    val id: String,
    val name: String,
    val shortName: String,
    val isBusStop: Boolean = false,
    /** Typical walking time (minutes) for a transfer inside this station. */
    val transferWalkMinutes: Int = 3,
    /** Null for stations the live API names but does not locate. */
    val location: GeoPoint? = null,
    /** True when this station represents the user's live GPS position ("Huidige locatie"). */
    val isCurrentLocation: Boolean = false,
    /** Optional OVapi timingPointCode / stopAreaCode or GTFS stop id. */
    val stopCode: String? = null,
    /** True for a street address or place from the search, which is not a stop itself. */
    val isAddress: Boolean = false,
    /** The NS code of a train station found through search, which gives it NS's own information. */
    val nsCode: String? = null,
) {
    /** A journey to or from a stop starts or ends right there, without a walk to or from somewhere else. */
    val isTransitStop: Boolean get() = !isCurrentLocation && !isAddress && id.isNotEmpty()
    val isBlank: Boolean get() = id.isEmpty()

    companion object {
        const val CURRENT_LOCATION_ID = "gps_current_location"
        const val EMPTY_STATION_ID = ""
        val Empty = Station(id = EMPTY_STATION_ID, name = "", shortName = "")
    }
}

enum class TransitMode(val code: String, val labelNl: String, val labelEn: String = labelNl) {
    INTERCITY("IC", "Intercity", "Intercity"),
    SPRINTER("SPR", "Sprinter", "Sprinter"),
    METRO("Metro", "Metro", "Metro"),
    TRAM("Tram", "Tram", "Tram"),
    BUS("Bus", "Bus", "Bus"),
    WALK("Lopen", "Lopen", "Walk"),
    BIKE("Fiets", "Fietsen", "Cycle");

    val isTrain: Boolean get() = this == INTERCITY || this == SPRINTER
}

/** Marks a leg as the stretch between the traveller's own start or end point and a stop. */
enum class AccessRole { FIRST_MILE, LAST_MILE }

/** Operators with their (approximate) brand colours as ARGB longs. */
enum class Operator(val displayName: String, val brandColor: Long, val onBrandColor: Long) {
    NS("NS", 0xFFFFC917, 0xFF003082),
    UOV("U-OV", 0xFFE2001A, 0xFFFFFFFF),
    HERMES("Hermes", 0xFF0067B1, 0xFFFFFFFF),
    GVB("GVB", 0xFF0066CC, 0xFFFFFFFF),
    RET("RET", 0xFFD91A2A, 0xFFFFFFFF),
    HTM("HTM", 0xFFE30613, 0xFFFFFFFF),
    ARRIVA("Arriva", 0xFF0096A6, 0xFFFFFFFF),
    QBUZZ("Qbuzz", 0xFFFF6600, 0xFFFFFFFF),
    EBS("EBS", 0xFF1E3A8A, 0xFFFFFFFF),
    CONNEXXION("Connexxion", 0xFF008542, 0xFFFFFFFF),

    /** Any other operator, in neutral colours. Its real name is in [JourneyLeg.operatorName]. */
    OTHER("", 0xFF4A5261, 0xFFFFFFFF),
}

enum class CrowdLevel(val labelNl: String, val persons: Int, val labelEn: String = labelNl) {
    QUIET("Rustig", 1, "Quiet"),
    MEDIUM("Gemiddeld", 2, "Moderate"),
    BUSY("Druk", 3, "Busy"),
}

enum class TimeMode(val labelNl: String, val labelEn: String = labelNl) {
    DEPART("Vertrek", "Depart"),
    ARRIVE("Aankomst", "Arrive"),
}

@Immutable
data class JourneyLeg(
    val tripId: String,
    val mode: TransitMode,
    val operator: Operator?,
    /** e.g. "IC 3500", "SPR 6900", "Bus 12". */
    val lineName: String,
    /** Final destination of the vehicle ("Richting"). */
    val direction: String,
    val from: Station,
    val to: Station,
    val plannedDeparture: LocalDateTime,
    val plannedArrival: LocalDateTime,
    val departureDelayMin: Int = 0,
    val arrivalDelayMin: Int = 0,
    val departurePlatform: String? = null,
    val plannedDeparturePlatform: String? = null,
    val arrivalPlatform: String? = null,
    val plannedArrivalPlatform: String? = null,
    val intermediateStops: List<String> = emptyList(),
    /** Null without a real forecast, which is most of the time: never assume a train is quiet. */
    val crowd: CrowdLevel? = null,
    /** Known positions between [from] and [to], in travel order. */
    val path: List<GeoPoint> = emptyList(),
    /**
     * The line the ride really follows over the ground (rails, roads), for the map. Empty when the source gave
     * none: the map then draws straight lines through [path]. Distances and fares keep using [path].
     */
    val shape: List<GeoPoint> = emptyList(),
    /** Length of a walking or cycling leg, when it was estimated. */
    val distanceMeters: Int? = null,
    val accessRole: AccessRole? = null,
    val accessMode: AccessMode? = null,
    /** The name the source gives an operator we have no branding for, such as "RRReis". */
    val operatorName: String? = null,
    /** Of a train. It is what tells that two sources mean the same train, and what its track is looked up by. */
    val trainNumber: String? = null,
    /** The source says this ride cannot be reached from the one before it. */
    val connectionMissed: Boolean = false,
    /** True when the live source reports this ride or one of its stops is cancelled. */
    val cancelled: Boolean = false,
    /** Line colour from the feed (e.g. Transitous `routeColor`) as an opaque ARGB Long. */
    val routeColor: Long? = null,
    /** Rolling stock family when known (e.g. `ICNG`, `SNG`, `SLT`, `VIRM`). */
    val trainType: String? = null,
    /** False when live GTFS-RT/KV78 telemetry was not attached (scheduled timetable only). */
    val isRealTime: Boolean = true,
) {
    val actualDeparture: LocalDateTime = plannedDeparture.plusMinutes(departureDelayMin.toLong())
    val actualArrival: LocalDateTime = plannedArrival.plusMinutes(arrivalDelayMin.toLong())
    val departurePlatformChanged: Boolean =
        departurePlatform != null && plannedDeparturePlatform != null &&
            departurePlatform != plannedDeparturePlatform
    val arrivalPlatformChanged: Boolean =
        arrivalPlatform != null && plannedArrivalPlatform != null &&
            arrivalPlatform != plannedArrivalPlatform
    val durationMin: Long = Duration.between(actualDeparture, actualArrival).toMinutes().coerceAtLeast(0L)
    val isTransit: Boolean = mode != TransitMode.WALK && mode != TransitMode.BIKE
    val brandColor: Long? = routeColor ?: operator?.brandColor
    val onBrandColor: Long? = routeColor?.let(::onBrandColorFor) ?: operator?.onBrandColor
}

/** Contrasting text/icon colour (dark ink on bright lines like NS yellow, white on dark lines). */
fun onBrandColorFor(argb: Long): Long {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    val luma = 0.299 * r + 0.587 * g + 0.114 * b
    return if (luma > 155.0) 0xFF0A0D14 else 0xFFFFFFFF
}

@Immutable
data class Journey(
    val id: String,
    val from: Station,
    val to: Station,
    val legs: List<JourneyLeg>,
    val fareCents: Int? = null,
    /** False only for a fare that came from the live API. */
    val fareIsEstimate: Boolean = true,
    val disruptions: List<Disruption> = emptyList(),
    /** The real NS price of the trains, when a bus or tram on the way keeps the total an estimate. */
    val liveTrainFareCents: Int? = null,
    /** Official NS share link (`shareUrl.uri`) when available. */
    val shareUrl: String? = null,
) {
    val firstMile: JourneyLeg? = legs.firstOrNull { it.accessRole == AccessRole.FIRST_MILE }
    val lastMile: JourneyLeg? = legs.lastOrNull { it.accessRole == AccessRole.LAST_MILE }
    val hasAccessLegs: Boolean = firstMile != null || lastMile != null
    val transitLegs: List<JourneyLeg> = legs.filter { it.isTransit }
    val departure: LocalDateTime = legs.first().actualDeparture
    val arrival: LocalDateTime = legs.last().actualArrival
    val plannedDeparture: LocalDateTime = legs.first().plannedDeparture
    val plannedArrival: LocalDateTime = legs.last().plannedArrival
    val durationMin: Long = Duration.between(departure, arrival).toMinutes().coerceAtLeast(0L)
    val transfers: Int = (transitLegs.size - 1).coerceAtLeast(0)
    private val timedLegs: List<JourneyLeg>
        get() = transitLegs.ifEmpty { legs }
    /** Largest positive (late) delay across transit legs (or all legs for walk-only journeys), >= 0. */
    val maxDelayMin: Int = timedLegs.maxOf { maxOf(it.departureDelayMin, it.arrivalDelayMin) }.coerceAtLeast(0)
    /** Most-early negative shift across transit legs (or all legs for walk-only journeys), <= 0. */
    val minDelayMin: Int = timedLegs.minOf { minOf(it.departureDelayMin, it.arrivalDelayMin) }.coerceAtMost(0)
    /** Signed departure delay of the first transit leg (or first leg for walk-only journeys). */
    val firstTransitDepartureDelayMin: Int = (transitLegs.firstOrNull() ?: legs.first()).departureDelayMin
    /** True when at least one transit leg (or a walk-only trip) has live realtime telemetry. */
    val hasRealTime: Boolean = transitLegs.isEmpty() || transitLegs.any { it.isRealTime }
    /** True when every transit leg (or a walk-only trip) has live realtime telemetry. */
    val allRealTime: Boolean = transitLegs.isEmpty() || transitLegs.all { it.isRealTime }
    /**
     * Single signed delay for summary badges, cards, notifications, and widgets:
     * - If the first transit leg departs early (`< 0`), always returns [firstTransitDepartureDelayMin] so
     *   travellers never miss an early boarding even when a later leg is delayed.
     * - Else if a transfer/later leg is early (`minDelayMin < 0`) by strictly more than [maxDelayMin],
     *   returns [minDelayMin] so an early connecting bus is never hidden behind a small `+1 min` delay.
     * - Otherwise returns [maxDelayMin] (`>= 0`).
     */
    val effectiveDelayMin: Int = when {
        firstTransitDepartureDelayMin < 0 -> firstTransitDepartureDelayMin
        minDelayMin < 0 && abs(minDelayMin) > maxDelayMin -> minDelayMin
        else -> maxDelayMin
    }
    val hasPlatformChange: Boolean =
        transitLegs.any { it.departurePlatformChanged || it.arrivalPlatformChanged }
    /** True when any leg of this journey has been cancelled by the operator. */
    val isCancelled: Boolean = legs.any { it.cancelled }
    /** Transfer descriptors between consecutive transit legs, using pure walking time without planner margins. */
    val transferInfos: List<TransferInfo> = run {
        val transitIndices = legs.indices.filter { legs[it].isTransit }
        if (transitIndices.size < 2) {
            emptyList()
        } else {
            (0 until transitIndices.lastIndex).map { i ->
                transferInfoBetween(transitIndices[i], transitIndices[i + 1])
            }
        }
    }
    /** Smallest transfer slack across all transfers in this journey, or null for direct trips. */
    val minTransferSlackMin: Int? = transferInfos.minOfOrNull { it.slackMinutes.toInt() }
    /** A ride that leaves before the one taking you there arrives (including required inter-stop walks), or ruled out by source. */
    val hasMissedConnection: Boolean = transitLegs.any { it.connectionMissed } ||
        transferInfos.any { it.isMissed }

    /**
     * True once the first transit ride (or the walk, for walk-only trips) has already left at [now].
     * Truncates [now] to whole minutes so a 17:34 departure is not marked departed at 17:34:01.
     */
    fun isDeparted(now: LocalDateTime): Boolean {
        val firstTimed = transitLegs.firstOrNull() ?: legs.first()
        return firstTimed.actualDeparture.isBefore(now.truncatedTo(ChronoUnit.MINUTES))
    }
}

private const val SAME_HUB_WALK_METERS = 100
private const val INTER_STOP_WALK_METERS = 200
private const val DEFAULT_TRANSFER_WALK_METERS_PER_MIN = 70f

/**
 * Pure walking minutes for a transfer walk leg, avoiding double-counting MOTIS's baked-in `additionalTransferTime`.
 * Uses [JourneyLeg.distanceMeters] when known (`round(meters / 70 m/min)`, >= 1), falling back to [JourneyLeg.durationMin].
 */
fun transferWalkMinutesOf(walkLeg: JourneyLeg): Int {
    val meters = walkLeg.distanceMeters
    return if (meters != null && meters > 0) {
        (meters / DEFAULT_TRANSFER_WALK_METERS_PER_MIN).roundToInt().coerceAtLeast(1)
    } else {
        walkLeg.durationMin.toInt().coerceAtLeast(1)
    }
}

/**
 * Computes the [TransferInfo] between two consecutive transit legs at [fromTransitLegIndex] and [toTransitLegIndex].
 * Shared by [Journey.hasMissedConnection], [Journey.minTransferSlackMin], and the timeline UI so missed-transfer
 * and slack calculations always agree.
 */
fun Journey.transferInfoBetween(fromTransitLegIndex: Int, toTransitLegIndex: Int): TransferInfo {
    val arriving = legs[fromTransitLegIndex]
    val next = legs[toTransitLegIndex]
    val between = if (toTransitLegIndex > fromTransitLegIndex + 1) {
        legs.subList(fromTransitLegIndex + 1, toTransitLegIndex).filterNot { it.isTransit }
    } else {
        emptyList()
    }
    val totalWalkMeters = if (between.isNotEmpty() && between.all { it.distanceMeters != null }) {
        between.sumOf { it.distanceMeters!! }
    } else {
        null
    }
    val sameHubName = arriving.to.name.equals(next.from.name, ignoreCase = true) ||
        arriving.to.name.stationNameKey() == next.from.name.stationNameKey()
    // Same-hub platform walks (e.g. CS Jaarbeurszijde C6 -> C3, ~32 m, distinct OpenOV stopIds) are NOT inter-stop walks.
    val distinctStops = !arriving.to.id.equals(next.from.id, ignoreCase = true) &&
        !sameHubName &&
        (totalWalkMeters ?: Int.MAX_VALUE) > SAME_HUB_WALK_METERS
    val longWalk = (totalWalkMeters ?: 0) > INTER_STOP_WALK_METERS ||
        between.any { (it.distanceMeters ?: 0) > INTER_STOP_WALK_METERS }
    val requiresInterStopWalk = between.isNotEmpty() && (distinctStops || longWalk)
    val walkMin = if (between.isNotEmpty()) {
        between.sumOf(::transferWalkMinutesOf)
    } else {
        arriving.to.transferWalkMinutes
    }
    val windowMin = Duration.between(arriving.actualArrival, next.actualDeparture).toMinutes()
    return TransferInfo(
        station = arriving.to,
        walkMinutes = walkMin,
        windowMinutes = windowMin,
        fromPlatform = arriving.arrivalPlatform,
        toPlatform = next.departurePlatform,
        fromMode = arriving.mode,
        toMode = next.mode,
        connectionMissed = next.connectionMissed,
        requiresInterStopWalk = requiresInterStopWalk,
    )
}

/** Info about a transfer between two transit legs, used for the walk-timer UI. */
@Immutable
data class TransferInfo(
    val station: Station,
    val walkMinutes: Int,
    val windowMinutes: Long,
    val fromPlatform: String?,
    val toPlatform: String?,
    val fromMode: TransitMode,
    val toMode: TransitMode,
    val connectionMissed: Boolean = false,
    /** True when the transfer requires walking between distinct stops (>200 m or different stop IDs). */
    val requiresInterStopWalk: Boolean = false,
) {
    val slackMinutes: Long = windowMinutes - walkMinutes
    /**
     * Intra-station changes allow a quick cross-platform change shorter than the generic station estimate;
     * inter-stop walks require at least [walkMinutes] to physically reach the next stop.
     */
    val isMissed: Boolean = connectionMissed || windowMinutes < 0L ||
        (requiresInterStopWalk && windowMinutes < walkMinutes.toLong())
}

@Immutable
data class Departure(
    val tripId: String,
    val station: Station,
    val plannedTime: LocalDateTime,
    val delayMin: Int,
    val mode: TransitMode,
    val operator: Operator,
    /** Short badge label: "IC", "SPR" or bus line number. */
    val badgeLabel: String,
    val lineName: String,
    val destination: String,
    val via: String?,
    val platform: String,
    val plannedPlatform: String,
    val crowd: CrowdLevel?,
    /** A service message or the operator's name, shown instead of the route when there is one. */
    val note: String? = null,
    val cancelled: Boolean = false,
    /** NS trains only: opens the train's stops and make-up. */
    val trainNumber: String? = null,
    /** Line colour from the feed (e.g. Transitous `routeColor`) as an opaque ARGB Long. */
    val routeColor: Long? = null,
    /** Raw MOTIS tripId for fetching full stop-by-stop vehicle route details (`/api/v1/trip`). */
    val rawTripId: String? = null,
    /** False when live GTFS-RT/KV78 telemetry was not attached (scheduled timetable only). */
    val isRealTime: Boolean = true,
    /** True when the live source reports this vehicle has already departed/passed the stop (e.g. KV78 `PASSED`). */
    val departed: Boolean = false,
) {
    val actualTime: LocalDateTime = plannedTime.plusMinutes(delayMin.toLong())
    val platformChanged: Boolean = platform != plannedPlatform
}
