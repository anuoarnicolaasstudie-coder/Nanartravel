package nl.nanartravel.app.alerts

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.ProgressStyle
import androidx.core.app.NotificationManagerCompat
import java.time.Duration
import java.time.ZoneId
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.R
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.tripLive

/**
 * The ongoing notification of a started trip, promoted to a Live Update (lock screen, Now Bar, status bar chip). The
 * whole journey is one line in `ProgressStyle`: a segment per leg in its line's colour, a point where each ride
 * starts, and the vehicle or walker moving along it ([TripIcons]). Promoted notifications cannot use custom views, so
 * this is the system's own template. Older Android shows a plain progress bar.
 */
internal object TripNotifications {
    const val CHANNEL_ID = "trip_live"
    const val NOTIFICATION_ID = 4_242
    const val ARRIVED_ID = 4_244

    fun build(context: Context, live: TripLive, s: AppStrings, actions: TripActions): Notification {
        live.missed?.let { return TripMissedNotifications.live(context, it, s, actions) }
        val content = TripLiveTexts.of(live, s)
        val track = live.track
        val style = ProgressStyle()
            .setProgressSegments(track.segments.map { ProgressStyle.Segment(it.length).setColor(it.color.toInt()) })
            .setProgressPoints(track.points.map { ProgressStyle.Point(it.position).setColor(it.color.toInt()) })
            .setProgress(track.progress)
            .setStyledByProgress(true)
            .setProgressTrackerIcon(TripIcons.tracker(context, track.mode, track.color))
            .setProgressEndIcon(TripIcons.destination(context))
        // The ride in the header, as a ride app shows its car: the one being travelled, or the next one to catch.
        val ride = live.journey.transitLegs.firstOrNull { it.actualArrival.isAfter(live.now) }
        val hero = ride?.let { TripIcons.hero(context, it.mode, TripTracks.colorOf(it)) }
        val builder = base(context, s)
            .setLargeIcon(hero)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setSubText(content.status)
            .setStyle(style)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setRequestPromotedOngoing(true)
            .addAction(0, s.stopTrip, actions.stop)
        live.step.nextEventAt?.let { at ->
            builder.setWhen(at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
            // The chip in the status bar and the Now Bar. Only while the trip is tracked, because only then is it
            // redrawn often enough to stay right; otherwise the chronometer above counts down by itself.
            if (live.tracking) {
                val minutes = Duration.between(live.now, at).toMinutes()
                builder.setShortCriticalText(if (minutes < 1) s.tripLive.now else s.tripLive.minutes(minutes))
            }
        }
        return builder.build()
    }

    fun show(context: Context, live: TripLive, s: AppStrings, actions: TripActions) =
        notify(context, NOTIFICATION_ID, build(context, live, s, actions))

    fun showArrived(context: Context, live: TripLive, s: AppStrings) {
        val builder = base(context, s)
            .setContentTitle(s.tripArrivedTitle)
            .setContentText(live.journey.to.name)
            .setAutoCancel(true)
            .setTimeoutAfter(ARRIVED_VISIBLE_MS)
        notify(context, ARRIVED_ID, builder.build())
    }

    fun base(context: Context, s: AppStrings, channel: String = CHANNEL_ID): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_train)
            .setColor(0xFF3E8BFF.toInt())
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(openApp(context))
            .setSubText(s.channelTripName)

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        NOTIFICATION_ID,
        Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun notify(context: Context, id: Int, notification: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Notifications are off. The trip still shows in the app.
        }
    }

    private const val ARRIVED_VISIBLE_MS = 120_000L
}
