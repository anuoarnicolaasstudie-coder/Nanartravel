package nl.nanartravel.app.alerts

import android.app.Notification
import android.content.Context
import android.text.SpannableStringBuilder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.i18n.tripLive
import nl.nanartravel.app.util.hhmm

/**
 * A missed ride: the live trip notification turns into what to do instead, and a separate alert makes sound once,
 * since a Live Update only alerts when it first shows. Both offer the trip the planner found, a way to say the alert
 * is wrong ("I'm on it"), and, with a tap on the notification, the planner with the other trips.
 */
internal object TripMissedNotifications {
    const val CHANNEL_ID = "trip_missed"
    const val ALERT_ID = 4_243

    private fun title(miss: TripMiss, s: AppStrings): CharSequence {
        val ride = miss.ride
        val text = if (miss.kind == MissKind.ON_PREVIOUS_RIDE) {
            s.tripLive.connectionLostTitle(ride.lineName, ride.actualDeparture.hhmm())
        } else {
            s.tripLive.missedTitle(ride.lineName, ride.actualDeparture.hhmm())
        }
        val danger = NotificationCompat.createSemanticStyleAnnotation(NotificationCompat.SEMANTIC_STYLE_DANGER)
        return SpannableStringBuilder().append(text, danger, 0)
    }

    private fun advice(miss: TripMiss, s: AppStrings): String {
        val alternative = miss.alternative ?: return s.tripLive.noAlternative
        val ride = alternative.transitLegs.firstOrNull() ?: return s.tripLive.noAlternative
        val platform = ride.departurePlatform?.let { s.platformLabel(ride.mode, it) }
        return s.tripLive.alternative(ride.lineName, ride.actualDeparture.hhmm(), platform, alternative.arrival.hhmm())
    }

    private fun builder(context: Context, channel: String, miss: TripMiss, s: AppStrings, actions: TripActions) =
        TripNotifications.base(context, s, channel)
            .setContentTitle(title(miss, s))
            .setContentText(advice(miss, s))
            .setStyle(NotificationCompat.BigTextStyle().bigText(advice(miss, s)))
            .setContentIntent(actions.otherTrips)
            // The suggested ride in the header, as on the live trip.
            .setLargeIcon(
                miss.alternative?.transitLegs?.firstOrNull()?.let { TripIcons.hero(context, it.mode, TripTracks.colorOf(it)) },
            )
            .apply {
                miss.alternative?.let { trip ->
                    val leaves = trip.transitLegs.firstOrNull()?.actualDeparture ?: trip.departure
                    addAction(0, s.tripLive.takeAlternative(leaves.hhmm()), actions.takeAlternative)
                }
            }
            // Wrong? One tap takes it back. The other trips are behind a tap on the notification itself.
            .addAction(0, s.tripLive.notMissed, actions.notMissed)

    /** The live trip notification while a ride is missed. It stays promoted, so it keeps its place in the Now Bar. */
    fun live(context: Context, miss: TripMiss, s: AppStrings, actions: TripActions): Notification =
        builder(context, TripNotifications.CHANNEL_ID, miss, s, actions)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(s.tripLive.missedChip)
            .addAction(0, s.stopTrip, actions.stop)
            .build()

    /** The one alert with sound. */
    fun alert(context: Context, miss: TripMiss, s: AppStrings, actions: TripActions) {
        val notification = builder(context, CHANNEL_ID, miss, s, actions)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        TripNotifications.notify(context, ALERT_ID, notification)
    }

    fun cancelAlert(context: Context) = NotificationManagerCompat.from(context).cancel(ALERT_ID)
}
