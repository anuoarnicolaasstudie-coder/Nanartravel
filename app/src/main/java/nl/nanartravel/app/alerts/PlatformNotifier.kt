package nl.nanartravel.app.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.R
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.tripLive
import nl.nanartravel.app.util.hhmm

/** Posts "Spoorwijziging" notifications and departure reminders, each on their own channel. */
class PlatformNotifier(
    private val context: Context,
    private val strings: () -> AppStrings,
) {

    /** Also renames existing channels, so call it again after a change of language. */
    fun createChannel() {
        val s = strings()
        val channel = NotificationChannel(CHANNEL_ID, s.channelPlatformName, NotificationManager.IMPORTANCE_HIGH)
            .apply { description = s.channelPlatformDesc }
        val reminders = NotificationChannel(REMINDER_CHANNEL_ID, s.channelReminderName, NotificationManager.IMPORTANCE_HIGH)
            .apply { description = s.channelReminderDesc }
        // Default importance: it is updated at every step, which must not ring each time.
        val trip = NotificationChannel(TripNotifications.CHANNEL_ID, s.channelTripName, NotificationManager.IMPORTANCE_DEFAULT)
            .apply {
                description = s.channelTripDesc
                setSound(null, null)
            }
        // A missed ride: one alert that rings, apart from the silent live trip.
        val missed = NotificationChannel(
            TripMissedNotifications.CHANNEL_ID,
            s.tripLive.channelAlerts,
            NotificationManager.IMPORTANCE_HIGH,
        )
        // Heads-up ping right before the traveller's alighting stop during a started trip.
        val alighting = NotificationChannel(
            TripNotifications.ALIGHTING_CHANNEL_ID,
            s.tripLive.channelAlightingName,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = s.tripLive.channelAlightingDesc }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannels(listOf(channel, reminders, trip, missed, alighting))
    }

    /** Posts a reminder with a live countdown. It removes itself once the countdown has run out. */
    fun showReminder(message: ReminderMessage) {
        if (!canNotify()) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            message.tripId?.let { putExtra(EXTRA_SCHEDULED_TRIP_ID, it) }
        }
        val notificationId = message.notificationKey.hashCode()
        val pending = PendingIntent.getActivity(
            context, notificationId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val countdownEndMs = message.countdownTo.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_train)
            .setColor(0xFF5AA9FF.toInt())
            .setContentTitle(message.title)
            .setContentText(message.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setWhen(countdownEndMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setTimeoutAfter(Duration.between(LocalDateTime.now(), message.countdownTo).toMillis().coerceAtLeast(1))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call; nothing else to show it on.
        }
    }

    fun canNotify(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun show(alert: PlatformAlert) {
        if (!canNotify()) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val s = strings()
        val text = s.platformChangeText(
            alert.lineName, alert.direction, alert.time.hhmm(), alert.newPlatform, alert.oldPlatform,
        ) + " · ${alert.stationName}"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_train)
            .setColor(0xFFFFB547.toInt())
            .setContentTitle(s.platformChangeTitle(alert.routeLabel))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(alert.key.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call; the in-app banner still shows.
        }
    }

    companion object {
        const val CHANNEL_ID = "platform_changes"
        const val REMINDER_CHANNEL_ID = "departure_reminders"

        /** On a notification's intent: the saved trip whose timeline to open. */
        const val EXTRA_SCHEDULED_TRIP_ID = "scheduled_trip_id"
    }
}
