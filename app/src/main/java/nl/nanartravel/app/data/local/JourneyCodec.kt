package nl.nanartravel.app.data.local

import com.google.gson.Gson
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.planning.withoutWalksInsideStops
import java.time.LocalDateTime

/**
 * Stores a whole [Journey] as JSON in a [ScheduledTripEntity]. Uses its own flat types rather than the
 * domain classes: Gson cannot read `LocalDateTime` by itself, and renaming a domain field must not make
 * saved trips unreadable. [decode] returns null for anything it cannot read.
 */
object JourneyCodec {
    private val gson = Gson()

    fun encode(journey: Journey): String = gson.toJson(StoredJourney.of(journey))

    fun decode(json: String): Journey? =
        runCatching { gson.fromJson(json, StoredJourney::class.java)?.toJourney() }.getOrNull()

    fun encodeStation(station: Station): String = gson.toJson(StoredStation.of(station))

    fun decodeStation(json: String): Station? =
        runCatching { gson.fromJson(json, StoredStation::class.java)?.toStation() }.getOrNull()
}

private data class StoredPoint(val lat: Double, val lng: Double)

private data class StoredStation(
    val id: String?,
    val name: String?,
    val shortName: String?,
    val isBusStop: Boolean?,
    val transferWalkMinutes: Int?,
    val location: StoredPoint?,
    // Absent in trips saved by older versions, which then read as false and null.
    val isCurrentLocation: Boolean?,
    val stopCode: String?,
    val isAddress: Boolean?,
    val nsCode: String?,
) {
    fun toStation(): Station {
        val safeId = id.orEmpty()
        val safeName = name.orEmpty()
        val safeShort = shortName?.takeIf { it.isNotEmpty() } ?: safeName.substringBefore(",").trim()
        return Station(
            id = safeId,
            name = safeName,
            shortName = safeShort,
            isBusStop = isBusStop ?: false,
            transferWalkMinutes = transferWalkMinutes ?: 3,
            location = location?.let { GeoPoint(it.lat, it.lng) },
            isCurrentLocation = (isCurrentLocation ?: false) || safeId == Station.CURRENT_LOCATION_ID,
            stopCode = stopCode,
            isAddress = isAddress ?: false,
            nsCode = nsCode,
        )
    }

    companion object {
        fun of(s: Station) = StoredStation(
            s.id, s.name, s.shortName, s.isBusStop, s.transferWalkMinutes, s.location?.let { StoredPoint(it.lat, it.lng) },
            s.isCurrentLocation, s.stopCode, s.isAddress, s.nsCode,
        )
    }
}

private data class StoredLeg(
    val tripId: String,
    val mode: String,
    val operator: String?,
    val lineName: String,
    val direction: String,
    val from: StoredStation,
    val to: StoredStation,
    val plannedDeparture: String,
    val plannedArrival: String,
    val departureDelayMin: Int,
    val arrivalDelayMin: Int,
    val departurePlatform: String?,
    val plannedDeparturePlatform: String?,
    val arrivalPlatform: String?,
    val plannedArrivalPlatform: String?,
    val intermediateStops: List<String>,
    val crowd: String?,
    val path: List<StoredPoint>,
    val distanceMeters: Int?,
    val accessRole: String?,
    val accessMode: String?,
    // Absent in trips saved by older versions, which then read as null.
    val operatorName: String?,
    val routeColor: Long?,
    val shape: List<StoredPoint>?,
    /** Lets a saved trip still look up its train: the track on the map, the make-up of the train. */
    val trainNumber: String?,
    val trainType: String? = null,
    val connectionMissed: Boolean = false,
    val cancelled: Boolean = false,
    val isRealTime: Boolean? = null,
) {
    fun toLeg() = JourneyLeg(
        tripId = tripId,
        mode = TransitMode.valueOf(mode),
        operator = operator?.let(Operator::valueOf),
        lineName = lineName,
        direction = direction,
        from = from.toStation(),
        to = to.toStation(),
        plannedDeparture = LocalDateTime.parse(plannedDeparture),
        plannedArrival = LocalDateTime.parse(plannedArrival),
        departureDelayMin = departureDelayMin,
        arrivalDelayMin = arrivalDelayMin,
        departurePlatform = departurePlatform,
        plannedDeparturePlatform = plannedDeparturePlatform,
        arrivalPlatform = arrivalPlatform,
        plannedArrivalPlatform = plannedArrivalPlatform,
        intermediateStops = intermediateStops,
        crowd = crowd?.let(CrowdLevel::valueOf),
        path = path.map { GeoPoint(it.lat, it.lng) },
        distanceMeters = distanceMeters,
        accessRole = accessRole?.let(AccessRole::valueOf),
        accessMode = accessMode?.let(AccessMode::valueOf),
        operatorName = operatorName,
        routeColor = routeColor,
        shape = shape.orEmpty().map { GeoPoint(it.lat, it.lng) },
        trainNumber = trainNumber,
        connectionMissed = connectionMissed,
        cancelled = cancelled,
        trainType = trainType,
        isRealTime = isRealTime ?: true,
    )

    companion object {
        fun of(l: JourneyLeg) = StoredLeg(
            tripId = l.tripId,
            mode = l.mode.name,
            operator = l.operator?.name,
            lineName = l.lineName,
            direction = l.direction,
            from = StoredStation.of(l.from),
            to = StoredStation.of(l.to),
            plannedDeparture = l.plannedDeparture.toString(),
            plannedArrival = l.plannedArrival.toString(),
            departureDelayMin = l.departureDelayMin,
            arrivalDelayMin = l.arrivalDelayMin,
            departurePlatform = l.departurePlatform,
            plannedDeparturePlatform = l.plannedDeparturePlatform,
            arrivalPlatform = l.arrivalPlatform,
            plannedArrivalPlatform = l.plannedArrivalPlatform,
            intermediateStops = l.intermediateStops,
            crowd = l.crowd?.name,
            path = l.path.map { StoredPoint(it.lat, it.lng) },
            distanceMeters = l.distanceMeters,
            accessRole = l.accessRole?.name,
            accessMode = l.accessMode?.name,
            operatorName = l.operatorName,
            routeColor = l.routeColor,
            shape = l.shape.map { StoredPoint(it.lat, it.lng) },
            trainNumber = l.trainNumber,
            trainType = l.trainType,
            connectionMissed = l.connectionMissed,
            cancelled = l.cancelled,
            isRealTime = l.isRealTime,
        )
    }
}

private data class StoredJourney(
    val id: String,
    val from: StoredStation,
    val to: StoredStation,
    val legs: List<StoredLeg>,
    val fareCents: Int?,
    val fareIsEstimate: Boolean,
    val liveTrainFareCents: Int? = null,
    val shareUrl: String? = null,
) {
    /** Trips saved by older versions can still hold a made-up walk inside a station, which goes here. */
    fun toJourney(): Journey {
        val start = from.toStation()
        val end = to.toStation()
        val cleaned = legs.map { it.toLeg() }.withoutWalksInsideStops(start, end)
        return Journey(id, start, end, cleaned, fareCents, fareIsEstimate, liveTrainFareCents = liveTrainFareCents, shareUrl = shareUrl)
    }

    companion object {
        fun of(j: Journey) = StoredJourney(
            j.id, StoredStation.of(j.from), StoredStation.of(j.to), j.legs.map(StoredLeg::of), j.fareCents, j.fareIsEstimate,
            j.liveTrainFareCents, j.shareUrl,
        )
    }
}
