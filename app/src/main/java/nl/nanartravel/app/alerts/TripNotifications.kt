package nl.nanartravel.app.alerts

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.ZoneId
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.i18n.AppStrings

/**
 * The ongoing notification of a started trip. It asks to be promoted to a Live Update (Android 16): on the lock screen,
 * at the top of the shade and as a status bar chip with the countdown. Older Android shows it as a normal notification.
 */
internal object TripNotifications {
    const val CHANNEL_ID = "trip_live"
    const val NOTIFICATION_ID = 4_242

    fun show(context: Context, journey: Journey, step: TripStep, s: AppStrings, stop: PendingIntent) {
        val text = TripNotificationTexts.of(journey, step, s)
        val builder = base(context, s)
            .setContentTitle(text.title)
            .setContentText(text.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setRequestPromotedOngoing(true)
            .setProgress(100, step.progressPercent, false)
            .addAction(0, s.stopTrip, stop)
        step.nextEventAt?.let { at ->
            builder.setWhen(at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        }
        notify(context, builder)
    }

    fun showArrived(context: Context, journey: Journey, s: AppStrings) {
        val builder = base(context, s)
            .setContentTitle(s.tripArrivedTitle)
            .setContentText(journey.to.name)
            .setAutoCancel(true)
            .setTimeoutAfter(ARRIVED_VISIBLE_MS)
        notify(context, builder)
    }

    private fun base(context: Context, s: AppStrings): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_train)
            .setColor(0xFF3E8BFF.toInt())
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(open)
            .setSubText(s.channelTripName)
    }

    private fun notify(context: Context, builder: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // Notifications are off. The trip still shows in the app.
        }
    }

    private const val ARRIVED_VISIBLE_MS = 120_000L
}
