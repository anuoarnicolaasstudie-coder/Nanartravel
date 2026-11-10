package nl.nanartravel.app.alerts

import android.app.PendingIntent
import android.text.SpannableStringBuilder
import androidx.core.app.NotificationCompat
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.components.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.i18n.AppStrings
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
    /** True while [TripTrackingService] follows the phone's position. */
    val tracking: Boolean,
    val missed: TripMiss?,
) {
    companion object {
        fun of(journey: Journey, now: LocalDateTime, position: GeoPoint?, tracking: Boolean, missed: TripMiss?) =
            TripLive(journey, now, TripProgress.stepAt(journey, now), TripTracks.of(journey, now, position), tracking, missed)
    }
}

/** What the buttons on the trip notifications do. */
class TripActions(val stop: PendingIntent, val takeAlternative: PendingIntent, val otherTrips: PendingIntent)

class TripLiveContent(val title: CharSequence, val text: CharSequence, val status: CharSequence)

internal object TripLiveTexts {
    fun of(live: TripLive, s: AppStrings): TripLiveContent {
        val base = TripNotificationTexts.of(live.journey, live.step, s)
        val walking = live.track.mode == TransitMode.WALK || live.track.mode == TransitMode.BIKE
        val left = live.track.metersLeft?.takeIf { walking }
        val text = if (left != null) "${s.tripLive.metersLeft(left)} · ${base.text}" else base.text
        return TripLiveContent(base.title, text, status(live.journey, s))
    }

    /** "Arrive 17:05 · On time", the state in the Android 17 semantic colours: safe, caution or danger. */
    fun status(journey: Journey, s: AppStrings): CharSequence {
        val delay = journey.maxDelayMin
        val (label, style) = when {
            delay <= 0 -> s.onTime to NotificationCompat.SEMANTIC_STYLE_SAFE
            delay <= MINOR_DELAY_MINUTES -> s.tripLive.delay(delay) to NotificationCompat.SEMANTIC_STYLE_CAUTION
            else -> s.tripLive.delay(delay) to NotificationCompat.SEMANTIC_STYLE_DANGER
        }
        return SpannableStringBuilder()
            .append(s.tripLive.arriveAt(journey.arrival.hhmm()))
            .append(" · ")
            .append(label, NotificationCompat.createSemanticStyleAnnotation(style), 0)
    }
}
