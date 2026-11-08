package nl.nanartravel.app.alerts

import java.time.Duration
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg

/** What the traveller is doing right now on a trip they started. */
enum class TripStepKind {
    /** Before the first ride, on foot or by bike to the stop. */
    GO_TO_STOP,
    /** Waiting for the first ride. */
    BOARD,
    /** Waiting for a later ride, after getting off the one before. */
    TRANSFER,
    /** On board, or walking from the last stop to the door. */
    MOVING,
    ARRIVED,
}

/**
 * One moment of a started trip. [leg] is the leg it is about: the ride to board, the one being travelled, or the walk.
 * [nextEventAt] is when this step ends, which is what the notification counts down to and when it is updated.
 */
data class TripStep(
    val kind: TripStepKind,
    val leg: JourneyLeg?,
    val nextEventAt: LocalDateTime?,
    /** 0 to 100, how much of the door-to-door time has passed. */
    val progressPercent: Int,
)

/** Pure trip logic, Android-free, so unit tests can cover every moment of a journey. */
object TripProgress {
    fun stepAt(journey: Journey, now: LocalDateTime): TripStep {
        val percent = progressPercent(journey, now)
        val current = journey.legs.firstOrNull { it.actualArrival.isAfter(now) }
            ?: return TripStep(TripStepKind.ARRIVED, null, null, 100)
        val index = journey.legs.indexOf(current)
        val ridden = journey.legs.take(index).any { it.isTransit }
        val step = when {
            now.isBefore(current.actualDeparture) && current.isTransit ->
                if (ridden) TripStepKind.TRANSFER else TripStepKind.BOARD
            now.isBefore(current.actualDeparture) -> TripStepKind.GO_TO_STOP
            !current.isTransit && !ridden -> TripStepKind.GO_TO_STOP
            else -> TripStepKind.MOVING
        }
        val until = if (now.isBefore(current.actualDeparture)) current.actualDeparture else current.actualArrival
        // Walking to the first stop is about the ride after it, which is what the traveller has to catch.
        val about = if (step == TripStepKind.GO_TO_STOP) journey.transitLegs.firstOrNull() ?: current else current
        return TripStep(step, about, until, percent)
    }

    private fun progressPercent(journey: Journey, now: LocalDateTime): Int {
        val total = Duration.between(journey.departure, journey.arrival).seconds.coerceAtLeast(1)
        val done = Duration.between(journey.departure, now).seconds
        return (done * 100 / total).toInt().coerceIn(0, 100)
    }
}
