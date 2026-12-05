package nl.nanartravel.app.data.model

import androidx.compose.runtime.Immutable
import java.time.Duration
import java.time.LocalDateTime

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
    val durationMin: Long = Duration.between(actualDeparture, actualArrival).toMinutes()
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
    val durationMin: Long = Duration.between(departure, arrival).toMinutes()
    val transfers: Int = (transitLegs.size - 1).coerceAtLeast(0)
    val maxDelayMin: Int = legs.maxOf { maxOf(it.departureDelayMin, it.arrivalDelayMin) }
    val hasPlatformChange: Boolean =
        transitLegs.any { it.departurePlatformChanged || it.arrivalPlatformChanged }
    /** True when any leg of this journey has been cancelled by the operator. */
    val isCancelled: Boolean = legs.any { it.cancelled }
    /** A ride that leaves before the one taking you there arrives (including required inter-stop walks), or ruled out by source. */
    val hasMissedConnection: Boolean = transitLegs.any { it.connectionMissed } ||
        hasImpossibleTransfer(legs)
}

private const val INTER_STOP_WALK_METERS = 200

private fun hasImpossibleTransfer(legs: List<JourneyLeg>): Boolean {
    val transitIndices = legs.indices.filter { legs[it].isTransit }
    for (i in 0 until transitIndices.lastIndex) {
        val arriving = legs[transitIndices[i]]
        val next = legs[transitIndices[i + 1]]
        if (next.actualDeparture.isBefore(arriving.actualArrival)) return true
        val interStopWalkMin = legs.subList(transitIndices[i] + 1, transitIndices[i + 1])
            .filter { !it.isTransit && (it.distanceMeters ?: 0) > INTER_STOP_WALK_METERS }
            .sumOf { it.durationMin.coerceAtLeast(1L) }
        if (interStopWalkMin > 0L && arriving.actualArrival.plusMinutes(interStopWalkMin).isAfter(next.actualDeparture)) {
            return true
        }
    }
    return false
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
) {
    val slackMinutes: Long = windowMinutes - walkMinutes
    /** Not the walk: planners allow a quick change across a platform that the estimated walk would rule out. */
    val isMissed: Boolean = connectionMissed || windowMinutes < 0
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
) {
    val actualTime: LocalDateTime = plannedTime.plusMinutes(delayMin.toLong())
    val platformChanged: Boolean = platform != plannedPlatform
}
