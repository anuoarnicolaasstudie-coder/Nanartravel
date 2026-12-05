package nl.nanartravel.app.alerts

import java.time.Duration
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode

/** One leg on the line: a ride in its line's colour, or a walk. [length] is in [TripTracks.TOTAL] units. */
data class TrackSegment(val length: Int, val color: Long, val mode: TransitMode, val isRide: Boolean)

/** A stop where a ride starts, at [position] on the line. */
data class TrackPoint(val position: Int, val color: Long)

/**
 * The whole journey as one line, with where the traveller is on it: what the Live Update draws, with the vehicle (or
 * the walker) of [mode] at [progress]. [fromLocation] tells whether the position came from the phone or the clock.
 */
data class TripTrack(
    val segments: List<TrackSegment>,
    val points: List<TrackPoint>,
    val progress: Int,
    val mode: TransitMode,
    val color: Long,
    val fromLocation: Boolean,
    /** What is left of the current leg in meters, when the position is on it. */
    val metersLeft: Int?,
    val operator: Operator? = null,
    val lineName: String? = null,
    val operatorName: String? = null,
    val trainType: String? = null,
)

object TripTracks {
    const val TOTAL = 1000
    const val WALK_COLOR = 0xFF9A9AA2
    const val ACCENT = 0xFF5AA9FF

    /** Every leg gets at least this share of the line, so a two minute walk is still something to see. */
    private const val MIN_SHARE = 0.08

    fun colorOf(leg: JourneyLeg): Long = if (leg.isTransit) leg.brandColor ?: ACCENT else WALK_COLOR

    fun of(journey: Journey, now: LocalDateTime, position: GeoPoint?): TripTrack {
        val legs = journey.legs
        val lengths = lengths(legs)
        val segments = legs.mapIndexed { i, leg -> TrackSegment(lengths[i], colorOf(leg), leg.mode, leg.isTransit) }
        val starts = lengths.runningFold(0) { sum, length -> sum + length }
        val points = legs.indices.filter { legs[it].isTransit }.map { TrackPoint(starts[it], colorOf(legs[it])) }
        val index = legs.indexOfFirst { it.actualArrival.isAfter(now) }
        if (index < 0) {
            val last = legs.last()
            return TripTrack(
                segments, points, TOTAL, last.mode, colorOf(last), false, null,
                last.operator, last.lineName, last.operatorName, last.trainType,
            )
        }
        val leg = legs[index]
        val onLine = position?.let { TripGeometry.project(it, TripGeometry.lineOf(leg)) }
            ?.takeIf { it.offLineMeters <= TripGeometry.toleranceMeters(leg, it.lengthMeters) }
        val fraction = onLine?.fraction ?: timeFraction(leg, now)
        val progress = starts[index] + (fraction * lengths[index]).toInt()
        val left = onLine?.let { (it.lengthMeters - it.alongMeters).toInt().coerceAtLeast(0) }
        return TripTrack(
            segments, points, progress.coerceIn(0, TOTAL), leg.mode, colorOf(leg), onLine != null, left,
            leg.operator, leg.lineName, leg.operatorName, leg.trainType,
        )
    }

    /** How much of [leg] the timetable says is done: none before it leaves, all of it on arrival. */
    fun timeFraction(leg: JourneyLeg, now: LocalDateTime): Double {
        val total = Duration.between(leg.actualDeparture, leg.actualArrival).seconds
        if (total <= 0) return if (now.isBefore(leg.actualDeparture)) 0.0 else 1.0
        val done = Duration.between(leg.actualDeparture, now).seconds
        return (done.toDouble() / total).coerceIn(0.0, 1.0)
    }

    /** Lengths by duration, each at least [MIN_SHARE], adding up to exactly [TOTAL]. */
    private fun lengths(legs: List<JourneyLeg>): List<Int> {
        val seconds = legs.map { Duration.between(it.actualDeparture, it.actualArrival).seconds.coerceAtLeast(60) }
        val sum = seconds.sum().toDouble()
        val shares = seconds.map { maxOf(it / sum, MIN_SHARE) }
        val scale = TOTAL / shares.sum()
        val lengths = shares.map { (it * scale).toInt().coerceAtLeast(1) }.toMutableList()
        lengths[lengths.lastIndex] += TOTAL - lengths.sum()
        return lengths
    }
}
