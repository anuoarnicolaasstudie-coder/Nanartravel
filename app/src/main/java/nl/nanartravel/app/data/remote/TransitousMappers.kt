package nl.nanartravel.app.data.remote

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.UpcomingStop
import nl.nanartravel.app.data.model.stationNameKey
import nl.nanartravel.app.data.planning.withoutWalksInsideStops

internal object TransitousMappers {
    private val nlZone: ZoneId = ZoneId.of("Europe/Amsterdam")
    private const val MUNICIPALITY_ADMIN_LEVEL = 8

    /** "Intercity", "Intercity IC23", "Sneltrein RE1", "RE19". Sprinter, Stoptrein and RB lines are the rest. */
    private val FastTrainRoute = Regex("\\b(intercity|sneltrein|ic\\s?\\d*|re\\s?\\d*)\\b", RegexOption.IGNORE_CASE)

    fun parseIsoInstant(raw: String?): LocalDateTime? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            Instant.parse(raw).atZone(nlZone).toLocalDateTime()
        }.getOrElse { NsApiMappers.parseDateTime(raw) }
    }

    /** A stop goes by its id, which ends the route at that stop instead of at a point inside the building. */
    fun formatPlaceParam(station: Station): String {
        if (station.isTransitStop && station.stopCode != null) return station.stopCode
        val loc = station.location
        return if (loc != null) {
            "${loc.lat},${loc.lng}"
        } else {
            station.stopCode ?: station.id
        }
    }

    /** The rough outline of the Netherlands, for a result that does not state its country. */
    fun isInNetherlands(dto: TransitousGeocodeMatchDto): Boolean {
        dto.country?.let { return it.equals("NL", ignoreCase = true) }
        val lat = dto.lat ?: return false
        val lon = dto.lon ?: return false
        return lat in 50.7..53.6 && lon in 3.3..7.3
    }

    /** The town or else municipality of a result: the most local area that is not a province. */
    private fun townOf(dto: TransitousGeocodeMatchDto): String? = dto.areas.orEmpty()
        .filter { (it.adminLevel ?: 0) >= MUNICIPALITY_ADMIN_LEVEL }
        .maxByOrNull { it.adminLevel ?: 0 }
        ?.name?.trim()?.takeIf { it.isNotEmpty() }

    fun mapGeocodeMatch(dto: TransitousGeocodeMatchDto): Station? {
        val found = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val isStop = dto.type.equals("STOP", ignoreCase = true)
        // Stops name their town themselves. "Hoofdstraat 1" exists all over the country and needs it added.
        val town = townOf(dto)?.takeUnless { isStop || found.contains(it, ignoreCase = true) }
        val name = if (town != null) "$found, $town" else found
        val id = dto.id?.trim()?.takeIf { it.isNotEmpty() } ?: name.lowercase()
        val lat = dto.lat
        val lon = dto.lon
        val modes = dto.modes.orEmpty().map { it.uppercase() }
        val isTrain = modes.any { "RAIL" in it || "TRAIN" in it || "HIGHSPEED" in it || "LONG_DISTANCE" in it }
        val isBusOrTram = !isTrain && (isStop || modes.isNotEmpty())
        val shortName = found.substringAfter(", ").take(24)
        return Station(
            id = id,
            name = name,
            shortName = shortName,
            isBusStop = isBusOrTram,
            location = if (lat != null && lon != null) GeoPoint(lat, lon) else null,
            stopCode = dto.id?.takeIf { isStop && it.isNotBlank() },
            isAddress = !isStop,
        )
    }

    fun mapStoptime(dto: TransitousStopEventDto, station: Station): Departure? {
        val place = dto.place ?: return null
        val planned = parseIsoInstant(place.scheduledDeparture ?: place.departure) ?: return null
        val actual = parseIsoInstant(place.departure) ?: planned
        val delay = Duration.between(planned, actual).toMinutes().toInt().coerceAtLeast(0)
        val mode = mapMode(dto.mode, dto.routeShortName)
        val operator = NsApiMappers.mapOperator(dto.agencyName, dto.agencyName)
        val badge = dto.routeShortName?.trim()?.takeIf { it.isNotEmpty() } ?: mode.code
        val lineName = if (mode == TransitMode.BUS || mode == TransitMode.TRAM || mode == TransitMode.METRO) {
            "${mode.code} $badge"
        } else {
            badge
        }
        val platform = place.track?.trim()?.takeIf { it.isNotEmpty() }
            ?: place.scheduledTrack?.trim()?.takeIf { it.isNotEmpty() }
            ?: "—"
        val plannedPlatform = place.scheduledTrack?.trim()?.takeIf { it.isNotEmpty() } ?: platform
        return Departure(
            // A trip can call twice at one stop area, as on a loop line, so its id alone does not identify a row.
            tripId = "${dto.tripId ?: "${station.id}-$lineName"}@$planned",
            station = station,
            plannedTime = planned,
            delayMin = delay,
            mode = mode,
            operator = operator,
            badgeLabel = badge,
            lineName = lineName,
            destination = dto.headsign?.trim().orEmpty(),
            via = null,
            platform = platform,
            plannedPlatform = plannedPlatform,
            crowd = null,
            note = dto.agencyName,
            cancelled = dto.cancelled == true || dto.tripCancelled == true,
            routeColor = parseRouteColor(dto.routeColor),
            rawTripId = dto.tripId?.trim()?.takeIf { it.isNotEmpty() },
            isRealTime = dto.realTime == true,
        )
    }

    fun mapItinerary(
        dto: TransitousItineraryDto,
        fallbackFrom: Station,
        fallbackTo: Station,
        stationLookup: (String) -> Station?,
    ): Journey? {
        val rawLegs = dto.legs.orEmpty()
        if (rawLegs.isEmpty() || rawLegs.any { it.cancelled == true || it.from?.cancelled == true || it.to?.cancelled == true }) {
            return null
        }
        val mapped = rawLegs.mapIndexedNotNull { idx, leg ->
            mapLeg(leg, idx, rawLegs.size, fallbackFrom, fallbackTo, stationLookup)
        }
        if (mapped.isEmpty()) return null
        val legs = mapped.withoutWalksInsideStops(fallbackFrom, fallbackTo)
        val id = NsApiMappers.fallbackJourneyId("motis", fallbackFrom.id, fallbackTo.id, legs)
        return Journey(
            id = id,
            from = fallbackFrom,
            to = fallbackTo,
            legs = legs,
            fareCents = null,
            fareIsEstimate = true,
        )
    }

    private fun mapLeg(
        leg: TransitousLegDto,
        index: Int,
        totalLegs: Int,
        fallbackFrom: Station,
        fallbackTo: Station,
        stationLookup: (String) -> Station?,
    ): JourneyLeg? {
        val fromPlace = leg.from ?: return null
        val toPlace = leg.to ?: return null
        val plannedDep = parseIsoInstant(leg.scheduledStartTime ?: fromPlace.scheduledDeparture ?: leg.startTime)
            ?: return null
        val actualDep = parseIsoInstant(leg.startTime ?: fromPlace.departure) ?: plannedDep
        val plannedArr = parseIsoInstant(leg.scheduledEndTime ?: toPlace.scheduledArrival ?: leg.endTime)
            ?: return null
        val actualArr = parseIsoInstant(leg.endTime ?: toPlace.arrival) ?: plannedArr
        val depDelay = Duration.between(plannedDep, actualDep).toMinutes().toInt().coerceAtLeast(0)
        val arrDelay = Duration.between(plannedArr, actualArr).toMinutes().toInt().coerceAtLeast(0)

        val mode = mapMode(leg.mode, leg.routeShortName)
        val isAccess = mode == TransitMode.WALK || mode == TransitMode.BIKE
        val fromStation = resolvePlace(fromPlace, if (index == 0) fallbackFrom else null, stationLookup)
        val toStation = resolvePlace(toPlace, if (index == totalLegs - 1) fallbackTo else null, stationLookup)
        val operator = if (isAccess) null else NsApiMappers.mapOperator(leg.agencyName, leg.agencyName)
        val shortRoute = leg.routeShortName?.trim().orEmpty()
        val lineName = when (mode) {
            TransitMode.WALK -> "Lopen"
            TransitMode.BIKE -> "Fiets"
            // Some names say it themselves: "Snelbus ipv trein", "FlixBus N1386".
            TransitMode.BUS -> when {
                shortRoute.isEmpty() -> "Bus"
                shortRoute.contains("bus", ignoreCase = true) -> shortRoute
                else -> "Bus $shortRoute"
            }
            TransitMode.TRAM -> if (shortRoute.isNotEmpty()) "Tram $shortRoute" else "Tram"
            TransitMode.METRO -> if (shortRoute.isNotEmpty()) "Metro $shortRoute" else "Metro"
            else -> shortRoute.ifEmpty { mode.code }
        }
        val intermediate = leg.intermediateStops.orEmpty().mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }
        val pathPoints = leg.intermediateStops.orEmpty().mapNotNull {
            if (it.lat != null && it.lon != null) GeoPoint(it.lat, it.lon) else null
        }
        return JourneyLeg(
            tripId = leg.tripId ?: "$index-$lineName-$plannedDep",
            mode = mode,
            operator = operator,
            lineName = lineName,
            direction = leg.headsign ?: toStation.name,
            from = fromStation,
            to = toStation,
            plannedDeparture = plannedDep,
            plannedArrival = plannedArr,
            departureDelayMin = depDelay,
            arrivalDelayMin = arrDelay,
            departurePlatform = fromPlace.track ?: fromPlace.scheduledTrack,
            plannedDeparturePlatform = fromPlace.scheduledTrack ?: fromPlace.track,
            arrivalPlatform = toPlace.track ?: toPlace.scheduledTrack,
            plannedArrivalPlatform = toPlace.scheduledTrack ?: toPlace.track,
            intermediateStops = intermediate,
            path = pathPoints,
            shape = leg.legGeometry?.points?.let { RouteShapes.decodePolyline(it, leg.legGeometry.precision ?: 7) }.orEmpty(),
            distanceMeters = leg.distance?.roundToInt(),
            operatorName = leg.agencyName?.trim()?.removeSuffix("-eu")?.takeIf { operator == Operator.OTHER && it.isNotEmpty() },
            trainNumber = leg.tripShortName?.trim()?.takeIf { mode.isTrain && it.isNotEmpty() },
            routeColor = if (isAccess) null else parseRouteColor(leg.routeColor),
            isRealTime = if (isAccess) true else leg.realTime == true,
        )
    }

    /** Six-digit hex colour from GTFS (`"0066CC"` or `"#0066CC"`), as an opaque ARGB Long. */
    fun parseRouteColor(raw: String?): Long? =
        raw?.trim()?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { 0xFF000000L or it }

    private fun resolvePlace(
        place: TransitousPlaceDto,
        fallback: Station?,
        stationLookup: (String) -> Station?,
    ): Station {
        place.stopId?.let { id -> stationLookup(id.lowercase())?.let { return it } }
        if (fallback != null && (place.name == null || place.name.equals("START", true) || place.name.equals("END", true))) {
            return fallback
        }
        val name = place.name?.trim()?.takeIf { it.isNotEmpty() } ?: fallback?.name ?: "—"
        return Station(
            id = place.stopId ?: name.lowercase(),
            name = name,
            shortName = name.substringAfter(", ").take(22),
            location = if (place.lat != null && place.lon != null) GeoPoint(place.lat, place.lon) else fallback?.location,
            stopCode = place.stopId,
        )
    }

    /** Transitous calls Intercity and Sprinter alike "regional rail", so only the route name tells them apart. */
    private fun regionalTrainMode(route: String?): TransitMode =
        if (route != null && FastTrainRoute.containsMatchIn(route)) TransitMode.INTERCITY else TransitMode.SPRINTER

    fun mapMode(raw: String?, route: String? = null): TransitMode = when (raw?.uppercase()) {
        "WALK" -> TransitMode.WALK
        "BIKE", "BICYCLE", "RENTAL" -> TransitMode.BIKE
        "BUS", "COACH" -> TransitMode.BUS
        "TRAM", "LIGHT_RAIL" -> TransitMode.TRAM
        "SUBWAY", "METRO" -> TransitMode.METRO
        "REGIONAL_RAIL", "SUBURBAN" -> regionalTrainMode(route)
        else -> TransitMode.INTERCITY
    }

    private data class MappedTripStop(
        val stopId: String?,
        val stop: UpcomingStop,
    )

    fun mapTripToDetails(itinerary: TransitousItineraryDto, departure: Departure): TrainDetails? {
        val legs = itinerary.legs.orEmpty()
        val leg = legs.firstOrNull { !departure.rawTripId.isNullOrBlank() && it.tripId == departure.rawTripId }
            ?: legs.firstOrNull {
                val m = mapMode(it.mode, it.routeShortName)
                m != TransitMode.WALK && m != TransitMode.BIKE
            }
            ?: return null
        val rawPlaces = listOfNotNull(leg.from) + leg.intermediateStops.orEmpty() + listOfNotNull(leg.to)
        val entries = rawPlaces.mapNotNull { place ->
            val name = place.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val planned = parseIsoInstant(
                place.scheduledDeparture ?: place.scheduledArrival ?: place.departure ?: place.arrival,
            ) ?: return@mapNotNull null
            val actual = parseIsoInstant(place.departure ?: place.arrival) ?: planned
            val delay = Duration.between(planned, actual).toMinutes().toInt().coerceAtLeast(0)
            val platform = place.track?.trim()?.takeIf { it.isNotEmpty() }
                ?: place.scheduledTrack?.trim()?.takeIf { it.isNotEmpty() }
            MappedTripStop(
                stopId = place.stopId?.trim()?.takeIf { it.isNotEmpty() },
                stop = UpcomingStop(name, planned, delay, platform, place.cancelled == true),
            )
        }
        if (entries.isEmpty()) return null
        val stops = sliceUpcomingStops(entries, departure)
        return TrainDetails(stops = stops).takeIf { stops.isNotEmpty() }
    }

    private fun sliceUpcomingStops(entries: List<MappedTripStop>, departure: Departure): List<UpcomingStop> {
        val code = departure.station.stopCode
        val byCode = if (!code.isNullOrBlank()) {
            entries.withIndex().filter { it.value.stopId == code }
                .minByOrNull { abs(Duration.between(it.value.stop.plannedTime, departure.plannedTime).toMinutes()) }
                ?.index
        } else {
            null
        }
        val targetName = if (departure.station.isCurrentLocation) {
            departure.note?.substringBefore(" · ")?.trim()
        } else {
            departure.station.name
        }
        val byName = if (byCode == null && !targetName.isNullOrBlank()) {
            val key = targetName.stationNameKey()
            entries.withIndex().filter { it.value.stop.name.stationNameKey() == key }
                .minByOrNull { abs(Duration.between(it.value.stop.plannedTime, departure.plannedTime).toMinutes()) }
                ?.index
        } else {
            null
        }
        val matchIdx = byCode ?: byName
        if (matchIdx != null) return entries.drop(matchIdx + 1).map { it.stop }
        val cutoff = departure.plannedTime.minusMinutes(2)
        val firstAfter = entries.indexOfFirst { !it.stop.plannedTime.isBefore(cutoff) }
        if (firstAfter < 0) return emptyList()
        val dropOne = !entries[firstAfter].stop.plannedTime.isAfter(departure.plannedTime.plusMinutes(1))
        val sliceFrom = if (dropOne) firstAfter + 1 else firstAfter
        return entries.drop(sliceFrom).map { it.stop }
    }
}
