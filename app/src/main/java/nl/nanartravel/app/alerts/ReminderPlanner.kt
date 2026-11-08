package nl.nanartravel.app.alerts

import java.time.Duration
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.accessLegText
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.util.hhmm

enum class ReminderKind { DEPARTURE, TRANSFER }

/** One alarm to arm. [transferIndex] says which transfer of the journey a TRANSFER alert is for. */
data class ReminderEvent(
    val kind: ReminderKind,
    val transferIndex: Int,
    val triggerAt: LocalDateTime,
)

/** What a reminder notification says. [countdownTo] drives its live countdown. */
data class ReminderMessage(
    val notificationKey: String,
    val tripId: Long?,
    val title: String,
    val text: String,
    val countdownTo: LocalDateTime,
)

/** Pure reminder logic: when to fire and what to say. Android-free, so unit tests can cover it. */
object ReminderPlanner {
    val LeadTimes = listOf(5, 10, 15, 30)
    private const val TRANSFER_ALERT_LEAD_MINUTES = 2L
    private const val PREVIEW_LEAD_MINUTES = 10L

    /** The choices that can still fire before this departure. */
    fun availableLeadTimes(departure: LocalDateTime, now: LocalDateTime): List<Int> =
        LeadTimes.filter { departure.minusMinutes(it.toLong()).isAfter(now) }

    /** The alarms a trip needs from [now] on. Moments that have passed are left out. */
    fun events(trip: ScheduledTrip, now: LocalDateTime): List<ReminderEvent> {
        val departure = trip.reminderMinutes?.let { minutes ->
            ReminderEvent(ReminderKind.DEPARTURE, 0, trip.journey.departure.minusMinutes(minutes.toLong()))
        }
        val transfers = if (trip.transferAlerts) {
            trip.journey.transitLegs.dropLast(1).mapIndexed { index, leg ->
                ReminderEvent(ReminderKind.TRANSFER, index, leg.actualArrival.minusMinutes(TRANSFER_ALERT_LEAD_MINUTES))
            }
        } else {
            emptyList()
        }
        return (listOfNotNull(departure) + transfers).filter { it.triggerAt.isAfter(now) }
    }

    /** "Over 10 min vertrekken". Null when the journey has already left, so a late alarm stays silent. */
    fun departureMessage(journey: Journey, tripId: Long?, now: LocalDateTime, strings: AppStrings): ReminderMessage? {
        if (!journey.departure.isAfter(now)) return null
        return departureMessageAt(journey, tripId, journey.departure, now, strings)
    }

    /** The test button's preview. Also works for a journey that has left, by counting down from now. */
    fun previewMessage(journey: Journey, now: LocalDateTime, strings: AppStrings): ReminderMessage {
        val target = if (journey.departure.isAfter(now)) journey.departure else now.plusMinutes(PREVIEW_LEAD_MINUTES)
        return departureMessageAt(journey, tripId = null, target, now, strings)
    }

    /** "Zo overstappen op Utrecht Centraal". Null when that transfer no longer exists or has passed. */
    fun transferMessage(
        journey: Journey,
        tripId: Long?,
        transferIndex: Int,
        now: LocalDateTime,
        strings: AppStrings,
    ): ReminderMessage? {
        val arriving = journey.transitLegs.getOrNull(transferIndex) ?: return null
        val next = journey.transitLegs.getOrNull(transferIndex + 1) ?: return null
        if (!next.actualDeparture.isAfter(now)) return null
        return ReminderMessage(
            notificationKey = "transfer-${journey.id}-$transferIndex",
            tripId = tripId,
            title = strings.transferSoonTitle(arriving.to.name),
            text = strings.boardingSentence(next.lineName, next.direction, next.actualDeparture.hhmm(), next.departurePlatform),
            countdownTo = next.actualDeparture,
        )
    }

    private fun departureMessageAt(
        journey: Journey,
        tripId: Long?,
        target: LocalDateTime,
        now: LocalDateTime,
        strings: AppStrings,
    ): ReminderMessage {
        val minutes = Duration.between(now, target).toMinutes().coerceAtLeast(1)
        val board = journey.transitLegs.firstOrNull()
        val boarding = board?.let { leg ->
            strings.boardingSentence(leg.lineName, leg.direction, leg.actualDeparture.hhmm(), leg.departurePlatform)
        }.orEmpty()
        val access = journey.firstMile?.let { leg ->
            strings.accessSentence(strings.accessLegText(leg), leg.to.name)
        }.orEmpty()
        return ReminderMessage(
            notificationKey = "departure-${journey.id}",
            tripId = tripId,
            title = strings.leaveInTitle(strings.duration(minutes), "${journey.from.shortName} → ${journey.to.shortName}"),
            text = access + boarding,
            countdownTo = target,
        )
    }
}
