package nl.nanartravel.app.data.mock

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.TransitRepository

internal data class TripStop(
    val station: Station,
    val plannedArrival: LocalDateTime,
    val plannedDeparture: LocalDateTime,
    val arrivalDelay: Int,
    val departureDelay: Int,
    val platform: String,
    val plannedPlatform: String,
) {
    val actualArrival: LocalDateTime get() = plannedArrival.plusMinutes(arrivalDelay.toLong())
    val actualDeparture: LocalDateTime get() = plannedDeparture.plusMinutes(departureDelay.toLong())
}

internal data class Trip(
    val id: String,
    val pattern: LinePattern,
    val stops: List<TripStop>,
    val crowd: CrowdLevel,
) {
    val destination: Station get() = stops.last().station
    fun indexOf(stationId: String): Int = stops.indexOfFirst { it.station.id == stationId }
}

/**
 * Realistic offline mock of the Dutch OV network. Timetables repeat every hour around "now",
 * so countdowns are always live. Delays, platform changes and crowding are pseudo-random but
 * stable per trip (seeded by the trip id), so refreshes don't flicker.
 */
class MockTransitRepository : TransitRepository {

    private val stationById = MockNetwork.stations.associateBy { it.id }

    override val stations: List<Station> = MockNetwork.stations
    override val boardStations: List<Station> = MockNetwork.boardStationIds.mapNotNull { stationById[it] }

    override fun station(id: String): Station? = stationById[id]

    // ---------------------------------------------------------------- trip generation

    private val idFormat = DateTimeFormatter.ofPattern("yyyyMMddHHmm")

    private data class WindowCacheKey(
        val fromMinute: LocalDateTime,
        val toMinute: LocalDateTime,
        val fromHasSubMinute: Boolean,
    )

    private val tripsCache = object : LinkedHashMap<WindowCacheKey, List<Trip>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<WindowCacheKey, List<Trip>>): Boolean =
            size > 32
    }

    internal fun tripsInWindow(from: LocalDateTime, to: LocalDateTime): List<Trip> {
        val key = WindowCacheKey(
            fromMinute = from.withSecond(0).withNano(0),
            toMinute = to.withSecond(0).withNano(0),
            fromHasSubMinute = from.second != 0 || from.nano != 0,
        )
        synchronized(tripsCache) {
            tripsCache[key]?.let { return it }
        }
        val result = ArrayList<Trip>()
        for (pattern in MockNetwork.patterns) {
            for (reverse in listOf(false, true)) {
                val totalMinutes = pattern.stops.last().minute.toLong()
                val first = if (reverse) pattern.reverseFirstMinute else pattern.firstMinute
                var day = from.toLocalDate().minusDays(1)
                while (!day.isAfter(to.toLocalDate())) {
                    var start = day.atStartOfDay().plusMinutes(first.toLong())
                    val dayEnd = day.plusDays(1).atStartOfDay()
                    while (start.isBefore(dayEnd)) {
                        val end = start.plusMinutes(totalMinutes + 15)
                        if (!start.isAfter(to) && !end.isBefore(from) && inService(start.toLocalTime())) {
                            result += buildTrip(pattern, reverse, start)
                        }
                        start = start.plusMinutes(pattern.headwayMin.toLong())
                    }
                    day = day.plusDays(1)
                }
            }
        }
        synchronized(tripsCache) {
            tripsCache[key] = result
        }
        return result
    }

    /** Service runs from 05:30 until 00:45. */
    private fun inService(t: LocalTime): Boolean =
        !t.isBefore(LocalTime.of(5, 30)) || t.isBefore(LocalTime.of(0, 45))

    private fun buildTrip(pattern: LinePattern, reverse: Boolean, start: LocalDateTime): Trip {
        val id = "${pattern.id}${if (reverse) "Z" else "N"}-${start.format(idFormat)}"
        val random = Random(id.hashCode())

        val roll = random.nextInt(100)
        val delay = when {
            roll < 65 -> 0
            roll < 85 -> random.nextInt(1, 4)
            else -> random.nextInt(4, 10)
        }
        val delayFromIndex = if (random.nextBoolean()) 0 else 1

        val hour = start.hour
        val rush = if (hour in 7..9 || hour in 16..18) 30 else 0
        val crowdRoll = random.nextInt(100) + rush
        val crowd = when {
            crowdRoll < 55 -> CrowdLevel.QUIET
            crowdRoll < 90 -> CrowdLevel.MEDIUM
            else -> CrowdLevel.BUSY
        }

        val total = pattern.stops.last().minute
        val ordered = if (reverse) pattern.stops.reversed() else pattern.stops
        val stops = ordered.mapIndexed { index, ps ->
            val arrOffset = if (reverse) total - (ps.minute + ps.dwell) else ps.minute
            val depOffset = if (reverse) total - ps.minute else ps.minute + ps.dwell
            val planned = if (reverse) ps.platformReverse else ps.platform
            val changed = pattern.mode != TransitMode.BUS && random.nextInt(100) < 10
            TripStop(
                station = stationById.getValue(ps.stationId),
                plannedArrival = start.plusMinutes(arrOffset.toLong()),
                plannedDeparture = start.plusMinutes(depOffset.toLong()),
                arrivalDelay = if (index >= delayFromIndex) delay else 0,
                departureDelay = if (index >= delayFromIndex) delay else 0,
                platform = if (changed) alternativePlatform(planned) else planned,
                plannedPlatform = planned,
            )
        }
        return Trip(id, pattern, stops, crowd)
    }

    // ---------------------------------------------------------------- departures board

    override fun departures(stationId: String, now: LocalDateTime, limit: Int): List<Departure> {
        val horizon = now.plusHours(3)
        return tripsInWindow(now.minusMinutes(30), horizon)
            .mapNotNull { trip ->
                val idx = trip.indexOf(stationId)
                if (idx < 0 || idx == trip.stops.lastIndex) return@mapNotNull null
                val stop = trip.stops[idx]
                if (stop.actualDeparture.isBefore(now) || stop.plannedDeparture.isAfter(horizon)) {
                    return@mapNotNull null
                }
                val viaCount = if (trip.pattern.mode == TransitMode.BUS) 1 else 2
                val via = trip.stops.subList(idx + 1, trip.stops.lastIndex)
                    .take(viaCount).joinToString(", ") { it.station.shortName }
                    .ifBlank { null }
                Departure(
                    tripId = trip.id,
                    station = stop.station,
                    plannedTime = stop.plannedDeparture,
                    delayMin = stop.departureDelay,
                    mode = trip.pattern.mode,
                    operator = trip.pattern.operator,
                    badgeLabel = trip.pattern.badgeLabel,
                    lineName = trip.pattern.lineName,
                    destination = trip.destination.name,
                    via = via,
                    platform = stop.platform,
                    plannedPlatform = stop.plannedPlatform,
                    crowd = trip.crowd,
                )
            }
            .sortedBy { it.actualTime }
            .take(limit)
    }

    // ---------------------------------------------------------------- journey planning

    private data class JourneyCacheKey(
        val fromId: String,
        val toId: String,
        val timeMinute: LocalDateTime,
        val hasSubMinute: Boolean,
        val mode: TimeMode,
        val transferBufferMinutes: Int,
    )

    private val journeysCache = object : LinkedHashMap<JourneyCacheKey, List<Journey>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<JourneyCacheKey, List<Journey>>): Boolean =
            size > 32
    }

    override fun planJourneys(
        fromId: String,
        toId: String,
        time: LocalDateTime,
        mode: TimeMode,
        options: JourneyOptions,
    ): List<Journey> {
        if (fromId == toId || stationById[fromId] == null || stationById[toId] == null) return emptyList()
        val cacheKey = JourneyCacheKey(
            fromId = fromId,
            toId = toId,
            timeMinute = time.withSecond(0).withNano(0),
            hasSubMinute = time.second != 0 || time.nano != 0,
            mode = mode,
            transferBufferMinutes = options.transferBufferMinutes,
        )
        synchronized(journeysCache) {
            journeysCache[cacheKey]?.let { return it }
        }
        val trips = when (mode) {
            TimeMode.DEPART -> tripsInWindow(time.minusMinutes(10), time.plusHours(5))
            TimeMode.ARRIVE -> tripsInWindow(time.minusHours(5), time.plusMinutes(10))
        }

        val candidates = ArrayList<Journey>()

        // Direct connections
        for (trip in trips) {
            val a = trip.indexOf(fromId)
            val b = trip.indexOf(toId)
            if (a >= 0 && b > a) candidates += journeyOf(listOf(legOf(trip, a, b)))
        }

        // One-transfer connections: trips that reach the destination, grouped by transfer station
        val reachingTarget = trips.filter { it.indexOf(toId) > 0 }
        for (trip1 in trips) {
            val a = trip1.indexOf(fromId)
            if (a < 0) continue
            for (k in a + 1 until trip1.stops.size) {
                val hub = trip1.stops[k].station
                if (hub.id == toId) break
                val leg1 = legOf(trip1, a, k)
                val best = reachingTarget
                    .asSequence()
                    .filter { it.id != trip1.id && it.pattern.id != trip1.pattern.id }
                    .mapNotNull { trip2 ->
                        val m = trip2.indexOf(hub.id)
                        val n = trip2.indexOf(toId)
                        if (m < 0 || n <= m) return@mapNotNull null
                        val walk = walkMinutes(hub, trip1.pattern.mode, trip2.pattern.mode)
                        val earliest = leg1.actualArrival.plusMinutes((walk + options.transferBufferMinutes).toLong())
                        if (trip2.stops[m].actualDeparture.isBefore(earliest)) null else Triple(trip2, m, n)
                    }
                    .minByOrNull { it.first.stops[it.second].actualDeparture }
                    ?: continue
                val leg2 = legOf(best.first, best.second, best.third)
                val walk = walkMinutes(hub, trip1.pattern.mode, best.first.pattern.mode)
                candidates += journeyOf(listOf(leg1, walkLeg(leg1, leg2, walk), leg2))
            }
        }

        val optimal = paretoFilter(candidates.distinctBy { it.id })
        val result = when (mode) {
            TimeMode.DEPART -> optimal
                .filter { !it.plannedDeparture.isBefore(time.minusMinutes(1)) }
                .sortedBy { it.departure }
                .take(6)
            TimeMode.ARRIVE -> optimal
                .filter { !it.arrival.isAfter(time) }
                .sortedByDescending { it.arrival }
                .take(6)
                .sortedBy { it.departure }
        }
        synchronized(journeysCache) {
            journeysCache[cacheKey] = result
        }
        return result
    }

    private fun walkMinutes(hub: Station, a: TransitMode, b: TransitMode): Int {
        val mixed = (a == TransitMode.BUS) != (b == TransitMode.BUS)
        return hub.transferWalkMinutes + if (mixed) 2 else 0
    }

    private fun legOf(trip: Trip, a: Int, b: Int): JourneyLeg {
        val from = trip.stops[a]
        val to = trip.stops[b]
        return JourneyLeg(
            tripId = trip.id,
            mode = trip.pattern.mode,
            operator = trip.pattern.operator,
            lineName = trip.pattern.lineName,
            direction = trip.destination.name,
            from = from.station,
            to = to.station,
            plannedDeparture = from.plannedDeparture,
            plannedArrival = to.plannedArrival,
            departureDelayMin = from.departureDelay,
            arrivalDelayMin = to.arrivalDelay,
            departurePlatform = from.platform,
            plannedDeparturePlatform = from.plannedPlatform,
            arrivalPlatform = to.platform,
            plannedArrivalPlatform = to.plannedPlatform,
            intermediateStops = trip.stops.subList(a + 1, b).map { it.station.name },
            crowd = trip.crowd,
            path = trip.stops.subList(a + 1, b).mapNotNull { it.station.location },
        )
    }

    private fun walkLeg(leg1: JourneyLeg, leg2: JourneyLeg, walk: Int) = JourneyLeg(
        tripId = "walk-${leg1.tripId}-${leg2.tripId}",
        mode = TransitMode.WALK,
        operator = null,
        lineName = "Overstappen",
        direction = leg2.from.name,
        from = leg1.to,
        to = leg2.from,
        plannedDeparture = leg1.actualArrival,
        plannedArrival = leg1.actualArrival.plusMinutes(walk.toLong()),
        departurePlatform = leg1.arrivalPlatform,
        arrivalPlatform = leg2.departurePlatform,
    )

    private fun journeyOf(legs: List<JourneyLeg>) = Journey(
        id = legs.filter { it.isTransit }.joinToString("+") { it.tripId },
        from = legs.first().from,
        to = legs.last().to,
        legs = legs,
    )

    private fun paretoFilter(journeys: List<Journey>): List<Journey> = journeys.filter { j ->
        journeys.none { k ->
            k !== j &&
                !k.departure.isBefore(j.departure) &&
                !k.arrival.isAfter(j.arrival) &&
                k.transfers <= j.transfers &&
                (k.departure.isAfter(j.departure) || k.arrival.isBefore(j.arrival) || k.transfers < j.transfers)
        }
    }

    companion object {
        /** 15 -> 16, 16 -> 15, "3" -> "4" ... keeps a letter suffix such as "3b". */
        internal fun alternativePlatform(platform: String): String {
            val digits = platform.takeWhile { it.isDigit() }
            if (digits.isEmpty()) return platform
            val n = digits.toInt()
            val alt = if (n % 2 == 1) n + 1 else (n - 1).coerceAtLeast(1)
            return alt.toString() + platform.drop(digits.length)
        }
    }
}
