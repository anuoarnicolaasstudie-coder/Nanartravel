package nl.nanartravel.app.ui.journey

import java.time.Duration
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransferInfo
import nl.nanartravel.app.data.model.TransitMode

/** How the vertical timeline rail connects above or below a row. */
enum class RailStyle { NONE, SOLID, DOTTED }

/** Pure display row for the journey detail timeline, independent of Compose and UI copy. */
sealed interface TimelineRow {
    val railAbove: RailStyle
    val railBelow: RailStyle
    val railColorAbove: Long?
    val railColorBelow: Long?

    data class Stop(
        val station: Station,
        val plannedTime: LocalDateTime,
        val actualTime: LocalDateTime,
        val delayMin: Int,
        val mode: TransitMode?,
        val platform: String?,
        val plannedPlatform: String?,
        val isTransitStop: Boolean,
        override val railAbove: RailStyle,
        override val railBelow: RailStyle,
        override val railColorAbove: Long? = null,
        override val railColorBelow: Long? = null,
    ) : TimelineRow

    data class Ride(
        val leg: JourneyLeg,
        val legIndex: Int,
        override val railAbove: RailStyle = RailStyle.SOLID,
        override val railBelow: RailStyle = RailStyle.SOLID,
        override val railColorAbove: Long? = leg.brandColor,
        override val railColorBelow: Long? = leg.brandColor,
    ) : TimelineRow

    data class Walk(
        val leg: JourneyLeg?,
        val legIndex: Int?,
        val mode: TransitMode,
        val durationMin: Long,
        val distanceMeters: Int?,
        val accessRole: AccessRole?,
        val stationForFacilities: Station?,
        val transfer: TransferInfo?,
        val navigationTarget: GeoPoint?,
        val showRouteOnMap: Boolean,
        val replanStation: Station?,
        override val railAbove: RailStyle = RailStyle.DOTTED,
        override val railBelow: RailStyle = RailStyle.DOTTED,
        override val railColorAbove: Long? = null,
        override val railColorBelow: Long? = null,
    ) : TimelineRow

    data class StationTransfer(
        val station: Station,
        val plannedArrival: LocalDateTime,
        val actualArrival: LocalDateTime,
        val arrivalDelayMin: Int,
        val plannedDeparture: LocalDateTime,
        val actualDeparture: LocalDateTime,
        val departureDelayMin: Int,
        val transfer: TransferInfo,
        val fromMode: TransitMode,
        val toMode: TransitMode,
        val fromPlatform: String?,
        val plannedFromPlatform: String?,
        val toPlatform: String?,
        val plannedToPlatform: String?,
        val replanStation: Station?,
        override val railAbove: RailStyle = RailStyle.SOLID,
        override val railBelow: RailStyle = RailStyle.SOLID,
        override val railColorAbove: Long?,
        override val railColorBelow: Long?,
    ) : TimelineRow
}

/** Builds the continuous vertical timeline of stops, rides, walks, and intra-station transfers for [journey]. */
fun timelineRowsOf(journey: Journey): List<TimelineRow> {
    if (journey.legs.isEmpty()) return emptyList()
    val rideIndices = journey.legs.indices.filter { journey.legs[it].isTransit }
    if (rideIndices.isEmpty()) return walkOnlyRows(journey.legs.first())

    val firstRideIdx = rideIndices.first()
    val lastRideIdx = rideIndices.last()
    val firstMileIdx = (0 until firstRideIdx).firstOrNull { !journey.legs[it].isTransit }
    val lastMileIdx = (lastRideIdx + 1 until journey.legs.size).firstOrNull { !journey.legs[it].isTransit }

    val rows = ArrayList<TimelineRow>(journey.legs.size * 2 + 2)
    if (firstMileIdx != null) {
        val fm = journey.legs[firstMileIdx]
        rows += stopRow(fm.from, fm.plannedDeparture, fm.actualDeparture, fm.departureDelayMin, null, null, null, RailStyle.NONE, RailStyle.DOTTED)
        rows += accessWalkRow(fm, firstMileIdx, fm.accessRole ?: AccessRole.FIRST_MILE)
    }

    val firstRide = journey.legs[firstRideIdx]
    rows += stopRow(
        station = firstRide.from,
        plannedTime = firstRide.plannedDeparture,
        actualTime = firstRide.actualDeparture,
        delayMin = firstRide.departureDelayMin,
        mode = firstRide.mode,
        platform = firstRide.departurePlatform,
        plannedPlatform = firstRide.plannedDeparturePlatform,
        railAbove = if (firstMileIdx != null) RailStyle.DOTTED else RailStyle.NONE,
        railBelow = RailStyle.SOLID,
        railColorBelow = firstRide.brandColor,
    )

    rideIndices.forEachIndexed { pos, legIdx ->
        val leg = journey.legs[legIdx]
        rows += TimelineRow.Ride(leg = leg, legIndex = legIdx)
        if (pos < rideIndices.lastIndex) {
            val nextLegIdx = rideIndices[pos + 1]
            rows.addTransferRows(journey, legIdx, nextLegIdx)
        }
    }

    val lastRide = journey.legs[lastRideIdx]
    rows += stopRow(
        station = lastRide.to,
        plannedTime = lastRide.plannedArrival,
        actualTime = lastRide.actualArrival,
        delayMin = lastRide.arrivalDelayMin,
        mode = lastRide.mode,
        platform = lastRide.arrivalPlatform,
        plannedPlatform = lastRide.plannedArrivalPlatform,
        railAbove = RailStyle.SOLID,
        railBelow = if (lastMileIdx != null) RailStyle.DOTTED else RailStyle.NONE,
        railColorAbove = lastRide.brandColor,
    )

    if (lastMileIdx != null) {
        val lm = journey.legs[lastMileIdx]
        rows += accessWalkRow(lm, lastMileIdx, lm.accessRole ?: AccessRole.LAST_MILE)
        rows += stopRow(lm.to, lm.plannedArrival, lm.actualArrival, lm.arrivalDelayMin, null, null, null, RailStyle.DOTTED, RailStyle.NONE)
    }
    return rows
}

private fun MutableList<TimelineRow>.addTransferRows(
    journey: Journey,
    legIdx: Int,
    nextLegIdx: Int,
) {
    val leg = journey.legs[legIdx]
    val nextLeg = journey.legs[nextLegIdx]
    val betweenIdx = (legIdx + 1 until nextLegIdx).firstOrNull { !journey.legs[it].isTransit }
    val walkLeg = betweenIdx?.let { journey.legs[it] }
    val walkMin = walkLeg?.durationMin?.toInt()?.coerceAtLeast(1) ?: leg.to.transferWalkMinutes
    val windowMin = Duration.between(leg.actualArrival, nextLeg.actualDeparture).toMinutes()
    val transfer = TransferInfo(
        station = leg.to,
        walkMinutes = walkMin,
        windowMinutes = windowMin,
        fromPlatform = leg.arrivalPlatform,
        toPlatform = nextLeg.departurePlatform,
        fromMode = leg.mode,
        toMode = nextLeg.mode,
        connectionMissed = nextLeg.connectionMissed,
    )
    val replanStation = leg.to.takeIf { transfer.isMissed }
    val sameStation = leg.to.id == nextLeg.from.id && (walkLeg == null || walkLeg.distanceMeters == null)
    if (sameStation) {
        this += TimelineRow.StationTransfer(
            station = leg.to,
            plannedArrival = leg.plannedArrival,
            actualArrival = leg.actualArrival,
            arrivalDelayMin = leg.arrivalDelayMin,
            plannedDeparture = nextLeg.plannedDeparture,
            actualDeparture = nextLeg.actualDeparture,
            departureDelayMin = nextLeg.departureDelayMin,
            transfer = transfer,
            fromMode = leg.mode,
            toMode = nextLeg.mode,
            fromPlatform = leg.arrivalPlatform,
            plannedFromPlatform = leg.plannedArrivalPlatform,
            toPlatform = nextLeg.departurePlatform,
            plannedToPlatform = nextLeg.plannedDeparturePlatform,
            replanStation = replanStation,
            railColorAbove = leg.brandColor,
            railColorBelow = nextLeg.brandColor,
        )
        return
    }
    this += stopRow(
        station = leg.to,
        plannedTime = leg.plannedArrival,
        actualTime = leg.actualArrival,
        delayMin = leg.arrivalDelayMin,
        mode = leg.mode,
        platform = leg.arrivalPlatform,
        plannedPlatform = leg.plannedArrivalPlatform,
        railAbove = RailStyle.SOLID,
        railBelow = RailStyle.DOTTED,
        railColorAbove = leg.brandColor,
    )
    this += TimelineRow.Walk(
        leg = walkLeg,
        legIndex = betweenIdx,
        mode = walkLeg?.mode ?: TransitMode.WALK,
        durationMin = walkLeg?.durationMin ?: walkMin.toLong(),
        distanceMeters = walkLeg?.distanceMeters,
        accessRole = null,
        stationForFacilities = null,
        transfer = transfer,
        navigationTarget = (walkLeg?.to?.location ?: nextLeg.from.location).takeIf { leg.to.id != nextLeg.from.id },
        showRouteOnMap = false,
        replanStation = replanStation,
    )
    this += stopRow(
        station = nextLeg.from,
        plannedTime = nextLeg.plannedDeparture,
        actualTime = nextLeg.actualDeparture,
        delayMin = nextLeg.departureDelayMin,
        mode = nextLeg.mode,
        platform = nextLeg.departurePlatform,
        plannedPlatform = nextLeg.plannedDeparturePlatform,
        railAbove = RailStyle.DOTTED,
        railBelow = RailStyle.SOLID,
        railColorBelow = nextLeg.brandColor,
    )
}

private fun accessWalkRow(leg: JourneyLeg, legIndex: Int, role: AccessRole): TimelineRow.Walk {
    val facilitiesStation = if (leg.mode == TransitMode.BIKE) {
        if (role == AccessRole.FIRST_MILE) leg.to else leg.from
    } else {
        null
    }
    return TimelineRow.Walk(
        leg = leg,
        legIndex = legIndex,
        mode = leg.mode,
        durationMin = leg.durationMin,
        distanceMeters = leg.distanceMeters,
        accessRole = role,
        stationForFacilities = facilitiesStation,
        transfer = null,
        navigationTarget = leg.to.location,
        showRouteOnMap = true,
        replanStation = null,
    )
}

private fun walkOnlyRows(leg: JourneyLeg): List<TimelineRow> = listOf(
    stopRow(leg.from, leg.plannedDeparture, leg.actualDeparture, leg.departureDelayMin, null, null, null, RailStyle.NONE, RailStyle.DOTTED),
    accessWalkRow(leg, legIndex = 0, role = leg.accessRole ?: AccessRole.FIRST_MILE),
    stopRow(leg.to, leg.plannedArrival, leg.actualArrival, leg.arrivalDelayMin, null, null, null, RailStyle.DOTTED, RailStyle.NONE),
)

private fun stopRow(
    station: Station,
    plannedTime: LocalDateTime,
    actualTime: LocalDateTime,
    delayMin: Int,
    mode: TransitMode?,
    platform: String?,
    plannedPlatform: String?,
    railAbove: RailStyle,
    railBelow: RailStyle,
    railColorAbove: Long? = null,
    railColorBelow: Long? = null,
) = TimelineRow.Stop(
    station = station,
    plannedTime = plannedTime,
    actualTime = actualTime,
    delayMin = delayMin,
    mode = mode,
    platform = platform,
    plannedPlatform = plannedPlatform,
    isTransitStop = station.isTransitStop,
    railAbove = railAbove,
    railBelow = railBelow,
    railColorAbove = railColorAbove,
    railColorBelow = railColorBelow,
)
