package nl.nanartravel.app.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.i18n.AppStrings

/**
 * A trip the traveller started: one ongoing notification that always shows the current step and counts down to the next.
 * No service runs. The system ticks the countdown, and an alarm at every step change wakes [TripReceiver] to refresh.
 */
class ActiveTripController(
    private val context: Context,
    private val strings: () -> AppStrings,
) {
    private val prefs = context.getSharedPreferences("nanartravel_trip", Context.MODE_PRIVATE)
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    private val _active = MutableStateFlow(prefs.getString(KEY_JOURNEY, null)?.let(JourneyCodec::decode))
    /** The started trip, or null. Survives the app being closed. */
    val active: StateFlow<Journey?> = _active.asStateFlow()

    fun start(journey: Journey) {
        show(journey, LocalDateTime.now())
    }

    fun stop() {
        alarmManager.cancel(tickIntent())
        NotificationManagerCompat.from(context).cancel(TripNotifications.NOTIFICATION_ID)
        prefs.edit().remove(KEY_JOURNEY).apply()
        _active.value = null
    }

    /** Shows [journey] as it stands at [now], with live times if the caller found them, and arms the next update. */
    fun show(journey: Journey, now: LocalDateTime) {
        val step = TripProgress.stepAt(journey, now)
        if (step.kind == TripStepKind.ARRIVED) {
            TripNotifications.showArrived(context, journey, strings())
            stop()
            return
        }
        prefs.edit().putString(KEY_JOURNEY, JourneyCodec.encode(journey)).apply()
        _active.value = journey
        TripNotifications.show(context, journey, step, strings(), stopIntent())
        step.nextEventAt?.let { arm(it.plusSeconds(5)) }
    }

    private fun arm(at: LocalDateTime) {
        val atMs = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (exact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, tickIntent())
                return
            }
        } catch (_: SecurityException) {
            // Revoked just after the check: an inexact alarm still updates the trip, a little late.
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, tickIntent())
    }

    private fun tickIntent(): PendingIntent = broadcast(TripReceiver.ACTION_TICK, 1)

    private fun stopIntent(): PendingIntent = broadcast(TripReceiver.ACTION_STOP, 2)

    private fun broadcast(action: String, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, TripReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val KEY_JOURNEY = "journey"
    }
}
