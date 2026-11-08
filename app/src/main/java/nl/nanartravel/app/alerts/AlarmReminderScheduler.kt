package nl.nanartravel.app.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.time.LocalDateTime
import java.time.ZoneId
import nl.nanartravel.app.data.repository.ReminderScheduler
import nl.nanartravel.app.data.repository.ScheduledTrip

/**
 * Arms reminders with [AlarmManager]. They fire to the minute when the user allows exact alarms, and
 * otherwise as an inexact alarm that the system may delay while the device dozes.
 */
class AlarmReminderScheduler(private val context: Context) : ReminderScheduler {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    override fun schedule(trip: ScheduledTrip) {
        cancel(trip)
        for (event in ReminderPlanner.events(trip, LocalDateTime.now())) {
            val triggerAtMs = event.triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            arm(triggerAtMs, pendingIntent(trip.id, event.kind, event.transferIndex))
        }
    }

    override fun cancel(trip: ScheduledTrip) {
        alarmManager.cancel(pendingIntent(trip.id, ReminderKind.DEPARTURE, 0))
        for (index in trip.journey.transitLegs.indices) {
            alarmManager.cancel(pendingIntent(trip.id, ReminderKind.TRANSFER, index))
        }
    }

    private fun arm(triggerAtMs: Long, pending: PendingIntent) {
        try {
            if (canScheduleExact()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                return
            }
        } catch (_: SecurityException) {
            // The permission was revoked just after the check, so fall through to an inexact alarm.
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
    }

    /** The data URI keeps the alarms of one trip apart: PendingIntents ignore extras when compared. */
    private fun pendingIntent(tripId: Long, kind: ReminderKind, transferIndex: Int): PendingIntent {
        val intent = Intent(context, DepartureReminderReceiver::class.java)
            .setAction(DepartureReminderReceiver.ACTION_FIRE)
            .setData(Uri.parse("nanartravel://reminder/$tripId/${kind.name}/$transferIndex"))
            .putExtra(DepartureReminderReceiver.EXTRA_TRIP_ID, tripId)
            .putExtra(DepartureReminderReceiver.EXTRA_KIND, kind.name)
            .putExtra(DepartureReminderReceiver.EXTRA_TRANSFER_INDEX, transferIndex)
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
