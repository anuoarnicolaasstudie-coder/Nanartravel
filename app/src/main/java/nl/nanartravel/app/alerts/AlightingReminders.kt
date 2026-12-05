package nl.nanartravel.app.alerts

import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.sqrt
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.lineName
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.i18n.tripLive
import nl.nanartravel.app.util.hhmm

/** Why an alighting reminder ping fired for a transit leg. */
enum class AlightingReason {
    /** Fresh GPS shows the traveller has passed the penultimate intermediate stop. */
    PENULTIMATE_STOP_PASSED,
    /** Fresh GPS shows the traveller is approaching the alighting stop along the track. */
    GPS_APPROACHING,
    /** Timetable fallback just before the leg's live arrival time. */
    CLOCK_FALLBACK,
}

/** A single transit leg that is ready for a heads-up "get off at next stop" notification. */
data class AlightingTrigger(
    val legIndex: Int,
    val leg: JourneyLeg,
    val nextTransitLeg: JourneyLeg?,
    val reason: AlightingReason,
    val dedupKey: String,
)

/** Localized title and body for an alighting heads-up notification. */
data class AlightingNotificationText(
    val title: String,
    val text: String,
    val isTransfer: Boolean,
)

/**
 * Pure get-off / alighting reminder logic for an active tracked trip. Combines GPS track detection
 * (passed penultimate intermediate stop or approaching [JourneyLeg.to]) with a timetable fallback
 * when GPS is unavailable, deduplicated once per `(tripKey, legIndex)`.
 */
object AlightingReminders {
    const val CLOCK_LEAD_SECONDS = 120L
    const val GPS_APPROACH_WINDOW_SECONDS = 300L
    const val TRAIN_APPROACH_METERS = 1_500.0
    const val LOCAL_APPROACH_METERS = 1_000.0
    const val PASSED_PENULTIMATE_MARGIN_METERS = 80.0
    const val MAX_PENULTIMATE_TRAIN_METERS = 4_000.0
    const val MAX_PENULTIMATE_LOCAL_METERS = 3_000.0
    const val MAX_CLOCK_SUPPRESS_TRAIN_METERS = 3_500.0
    const val MAX_CLOCK_SUPPRESS_LOCAL_METERS = 2_000.0

    private const val MIN_DEPARTED_METERS = 150.0
    private const val MIN_SHORT_LEAD_SECONDS = 15L
    private const val SAME_STOP_METERS = 50.0
    private const val METERS_PER_DEGREE = 111_320.0

    fun dedupKey(tripKey: String, legIndex: Int): String = "$tripKey#$legIndex"

    /** Timetable fallback trigger time for [leg] (~2 min before live arrival, scaled for very short rides). */
    fun clockTriggerAt(leg: JourneyLeg): LocalDateTime {
        val durationSeconds = Duration.between(leg.actualDeparture, leg.actualArrival).seconds
        if (durationSeconds <= 0L) return leg.actualDeparture
        val leadSeconds = minOf(CLOCK_LEAD_SECONDS, (durationSeconds / 2L).coerceAtLeast(MIN_SHORT_LEAD_SECONDS))
        return leg.actualArrival.minusSeconds(leadSeconds)
    }

    /** When brief approach GPS should turn on before [leg.actualArrival] so battery stays low mid-ride. */
    fun gpsApproachStart(leg: JourneyLeg): LocalDateTime {
        val durationSeconds = Duration.between(leg.actualDeparture, leg.actualArrival).seconds
        if (durationSeconds <= GPS_APPROACH_WINDOW_SECONDS + 60L) {
            return leg.actualDeparture.plusSeconds(minOf(30L, (durationSeconds / 4L).coerceAtLeast(0L)))
        }
        return leg.actualArrival.minusSeconds(GPS_APPROACH_WINDOW_SECONDS)
    }

    /** Next wake moment for alighting reminders (approach GPS window or clock fallback), or null. */
    fun nextWake(
        journey: Journey,
        now: LocalDateTime,
        tripKey: String = journey.id,
        alertedKeys: Set<String> = emptySet(),
    ): LocalDateTime? = journey.legs.withIndex()
        .filter { (index, leg) ->
            leg.isTransit && leg.actualArrival.isAfter(now) && dedupKey(tripKey, index) !in alertedKeys
        }
        .flatMap { (_, leg) -> listOf(gpsApproachStart(leg), clockTriggerAt(leg)) }
        .filter { it.isAfter(now) }
        .minOrNull()

    /** True while approaching an un-alerted active transit leg's stop so brief GPS can run. */
    fun needsApproachGps(
        journey: Journey,
        now: LocalDateTime,
        tripKey: String = journey.id,
        alertedKeys: Set<String> = emptySet(),
        missedRideTripId: String? = null,
    ): Boolean {
        val (index, leg) = activeTransitLeg(journey, now) ?: return false
        if (missedRideTripId != null && missedRideTripId == leg.tripId) return false
        if (dedupKey(tripKey, index) in alertedKeys) return false
        return !now.isBefore(gpsApproachStart(leg))
    }

    /**
     * Evaluates whether an alighting heads-up ping should fire right now for the active transit leg.
     * Returns null when disabled, not currently aboard a transit leg, already alerted for this leg,
     * missed this ride, or not yet approaching [JourneyLeg.to].
     */
    fun evaluate(
        journey: Journey,
        now: LocalDateTime,
        position: GeoPoint?,
        enabled: Boolean,
        tripKey: String = journey.id,
        alertedKeys: Set<String> = emptySet(),
        missedRideTripId: String? = null,
    ): AlightingTrigger? {
        if (!enabled) return null
        val (legIndex, leg) = activeTransitLeg(journey, now) ?: return null
        if (missedRideTripId != null && missedRideTripId == leg.tripId) return null
        val key = dedupKey(tripKey, legIndex)
        if (key in alertedKeys) return null
        val nextTransit = journey.legs.drop(legIndex + 1).firstOrNull { it.isTransit }

        val line = fullLineOf(leg)
        val onLine = position?.let { TripGeometry.project(it, line) }
            ?.takeIf { it.lengthMeters > 0.0 && it.offLineMeters <= TripGeometry.toleranceMeters(leg, it.lengthMeters) }

        if (onLine != null) {
            val minDeparted = minOf(MIN_DEPARTED_METERS, onLine.lengthMeters * 0.25)
            val departed = onLine.alongMeters >= minDeparted
            val remainingMeters = (onLine.lengthMeters - onLine.alongMeters).coerceAtLeast(0.0)
            val penultimate = penultimateStopPoint(leg)
            if (departed && penultimate != null) {
                val penProj = TripGeometry.project(penultimate, line)
                if (penProj != null) {
                    val maxPenMeters = if (leg.mode.isTrain) MAX_PENULTIMATE_TRAIN_METERS else MAX_PENULTIMATE_LOCAL_METERS
                    val distAfterPen = (onLine.lengthMeters - penProj.alongMeters).coerceAtLeast(0.0)
                    val margin = minOf(PASSED_PENULTIMATE_MARGIN_METERS, distAfterPen * 0.25)
                    if (distAfterPen <= maxPenMeters && onLine.alongMeters >= penProj.alongMeters + margin) {
                        return AlightingTrigger(legIndex, leg, nextTransit, AlightingReason.PENULTIMATE_STOP_PASSED, key)
                    }
                }
            }
            val baseApproach = if (leg.mode.isTrain) TRAIN_APPROACH_METERS else LOCAL_APPROACH_METERS
            val approachThreshold = minOf(baseApproach, onLine.lengthMeters * 0.45)
            if (departed && remainingMeters <= approachThreshold) {
                return AlightingTrigger(legIndex, leg, nextTransit, AlightingReason.GPS_APPROACHING, key)
            }
        }

        val clockAt = clockTriggerAt(leg)
        if (!now.isBefore(clockAt)) {
            val suppressMeters = if (leg.mode.isTrain) MAX_CLOCK_SUPPRESS_TRAIN_METERS else MAX_CLOCK_SUPPRESS_LOCAL_METERS
            val clearlyFarByGps = onLine != null && (onLine.lengthMeters - onLine.alongMeters) > suppressMeters
            if (!clearlyFarByGps) {
                return AlightingTrigger(legIndex, leg, nextTransit, AlightingReason.CLOCK_FALLBACK, key)
            }
        }
        return null
    }

    /** Formats localized heads-up notification copy for [trigger] (transfer vs destination stop). */
    fun formatText(trigger: AlightingTrigger, s: AppStrings): AlightingNotificationText {
        val title = s.tripLive.alightingTitle(trigger.leg.to.name)
        val next = trigger.nextTransitLeg
        return if (next != null) {
            val platform = next.departurePlatform?.let { s.platformLabel(next.mode, it) }
            AlightingNotificationText(
                title = title,
                text = s.tripLive.alightingTransferBody(s.lineName(next), next.actualDeparture.hhmm(), platform),
                isTransfer = true,
            )
        } else {
            val platform = trigger.leg.arrivalPlatform?.let { s.platformLabel(trigger.leg.mode, it) }
            AlightingNotificationText(
                title = title,
                text = s.tripLive.alightingDestinationBody(trigger.leg.actualArrival.hhmm(), platform),
                isTransfer = false,
            )
        }
    }

    private fun activeTransitLeg(journey: Journey, now: LocalDateTime): IndexedValue<JourneyLeg>? =
        journey.legs.withIndex().firstOrNull { (_, leg) ->
            leg.isTransit && !now.isBefore(leg.actualDeparture) && leg.actualArrival.isAfter(now)
        }

    /** Full route polyline from origin to destination so distances to [JourneyLeg.to] stay accurate even without `shape`. */
    internal fun fullLineOf(leg: JourneyLeg): List<GeoPoint> {
        if (leg.shape.size >= 2) return leg.shape
        val points = buildList {
            leg.from.location?.let(::add)
            addAll(leg.path)
            leg.to.location?.let(::add)
        }
        if (points.size < 2) return emptyList()
        return points.fold(mutableListOf()) { acc, pt ->
            if (acc.isEmpty() || distanceMeters(acc.last(), pt) > 1.0) acc.add(pt)
            acc
        }
    }

    /** Last intermediate stop coordinate before [JourneyLeg.to], handling both mapper and endpoint-inclusive paths. */
    internal fun penultimateStopPoint(leg: JourneyLeg): GeoPoint? {
        if (leg.path.isEmpty()) return null
        val fromLoc = leg.from.location
        val toLoc = leg.to.location
        return leg.path.lastOrNull { pt ->
            (fromLoc == null || distanceMeters(pt, fromLoc) > SAME_STOP_METERS) &&
                (toLoc == null || distanceMeters(pt, toLoc) > SAME_STOP_METERS)
        }
    }

    internal fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
        val scaleX = METERS_PER_DEGREE * cos(Math.toRadians((a.lat + b.lat) * 0.5))
        val dx = (b.lng - a.lng) * scaleX
        val dy = (b.lat - a.lat) * METERS_PER_DEGREE
        return sqrt(dx * dx + dy * dy)
    }
}
