package nl.nanartravel.app.alerts

import android.app.PendingIntent
import android.text.SpannableStringBuilder
import androidx.core.app.NotificationCompat
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.kit.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.liquid
import nl.nanartravel.app.ui.i18n.tripLive
import nl.nanartravel.app.util.hhmm

/** A ride the traveller missed, with the trip to take instead when the planner found one. */
data class TripMiss(val ride: JourneyLeg, val kind: MissKind, val alternative: Journey?)

/** Everything the live trip notification shows, worked out once per redraw. */
data class TripLive(
    val journey: Journey,
    val now: LocalDateTime,
    val step: TripStep,
    val track: TripTrack,
    val missed: TripMiss?,
    /** When the live times were last checked, or null when never. */
    val checkedAt: LocalDateTime?,
) {
    companion object {
        /** [position] is the phone's, when a recent fix knows it. Without one the timetable places the traveller. */
        fun of(journey: Journey, now: LocalDateTime, position: GeoPoint?, missed: TripMiss?, checkedAt: LocalDateTime?) =
            TripLive(journey, now, TripProgress.stepAt(journey, now), TripTracks.of(journey, now, position), missed, checkedAt)
    }
}

/** What the buttons on the trip notifications do. */
class TripActions(
    val stop: PendingIntent,
    val refresh: PendingIntent,
    val takeAlternative: PendingIntent,
    val notMissed: PendingIntent,
    val otherTrips: PendingIntent,
)

class TripLiveContent(val title: CharSequence, val text: CharSequence, val status: CharSequence)

internal data class TripLiveStatus(val label: String, val style: Int)

internal object TripLiveTexts {
    fun of(live: TripLive, s: AppStrings): TripLiveContent {
        val base = TripNotificationTexts.of(live.journey, live.step, s)
        val walking = live.track.mode == TransitMode.WALK || live.track.mode == TransitMode.BIKE
        val left = live.track.metersLeft?.takeIf { walking }
        val text = if (left != null) "${s.tripLive.metersLeft(left)} · ${base.text}" else base.text
        return TripLiveContent(base.title, text, status(live.journey, s, live.checkedAt))
    }

    /** Pure status label + Android semantic style so JVM tests can verify early, delayed, cancelled, missed, and scheduled states. */
    fun statusDescriptor(journey: Journey, s: AppStrings): TripLiveStatus {
        val delay = journey.effectiveDelayMin
        return when {
            journey.isCancelled -> TripLiveStatus(s.cancelledLabel, NotificationCompat.SEMANTIC_STYLE_DANGER)
            journey.hasMissedConnection -> TripLiveStatus(s.missedConnection, NotificationCompat.SEMANTIC_STYLE_DANGER)
            delay < 0 -> TripLiveStatus(s.tripLive.delay(delay), NotificationCompat.SEMANTIC_STYLE_DANGER)
            delay > MINOR_DELAY_MINUTES -> TripLiveStatus(s.tripLive.delay(delay), NotificationCompat.SEMANTIC_STYLE_DANGER)
            delay > 0 -> TripLiveStatus(s.tripLive.delay(delay), NotificationCompat.SEMANTIC_STYLE_CAUTION)
            !journey.hasRealTime -> TripLiveStatus(s.liquid.scheduledOnlyLabel, NotificationCompat.SEMANTIC_STYLE_CAUTION)
            else -> TripLiveStatus(s.onTime, NotificationCompat.SEMANTIC_STYLE_SAFE)
        }
    }

    /**
     * "Arrive 17:05 · On time · ↻ 16:41": the state in the Android 17 semantic colours (safe, caution or danger), and
     * when the times were last checked, so the traveller can tell fresh times from old ones.
     */
    fun status(journey: Journey, s: AppStrings, checkedAt: LocalDateTime?): CharSequence {
        val (label, style) = statusDescriptor(journey, s)
        return SpannableStringBuilder()
            .append(s.tripLive.arriveAt(journey.arrival.hhmm()))
            .append(" · ")
            .append(label, NotificationCompat.createSemanticStyleAnnotation(style), 0)
            .apply { checkedAt?.let { append(" · ").append(s.tripLive.checkedAt(it.hhmm())) } }
    }
}
