package nl.nanartravel.app.ui.planner

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import java.time.ZoneId
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.util.hhmm

private val nlZone: ZoneId = ZoneId.of("Europe/Amsterdam")

/** Formats a concise summary of [journey] (including NS `shareUrl` when available) for sharing or calendar notes. */
internal fun formatJourneySummary(journey: Journey, s: AppStrings): String = buildString {
    append("${journey.from.name} → ${journey.to.name}\n")
    append("${journey.departure.hhmm()} → ${journey.arrival.hhmm()} (${s.duration(journey.durationMin)})\n")
    journey.transitLegs.forEach { leg ->
        append("• ${leg.actualDeparture.hhmm()} ${leg.lineName} → ${leg.to.shortName}")
        leg.departurePlatform?.let { append(" (${s.platformLabel(leg.mode, it)})") }
        append("\n")
    }
    journey.shareUrl?.let { append(it) }
}.trim()

/** Launches the Android share sheet for [journey]. */
internal fun shareJourney(context: Context, journey: Journey, s: AppStrings) {
    val text = formatJourneySummary(journey, s)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "${journey.from.shortName} → ${journey.to.shortName}")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, s.shareTrip))
    }
}

/** Opens the user's calendar app pre-filled with [journey]'s start/end times, stations, and legs. */
internal fun addJourneyToCalendar(context: Context, journey: Journey, s: AppStrings) {
    val startMs = journey.departure.atZone(nlZone).toInstant().toEpochMilli()
    val endMs = journey.arrival.atZone(nlZone).toInstant().toEpochMilli()
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, "${journey.from.shortName} → ${journey.to.shortName}")
        putExtra(CalendarContract.Events.EVENT_LOCATION, journey.from.name)
        putExtra(CalendarContract.Events.DESCRIPTION, formatJourneySummary(journey, s))
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
    }
    runCatching { context.startActivity(intent) }
}
