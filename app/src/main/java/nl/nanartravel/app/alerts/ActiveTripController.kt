package nl.nanartravel.app.alerts

import android.app.AlarmManager
import android.app.Notification
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.i18n.AppStrings

/**
 * A trip the traveller started: one Live Update that shows where they are on the journey and what to do next.
 * [TripTrackingService] feeds it the phone's position while location is allowed. Without it the trip still runs on the
 * clock: an alarm at every step change wakes [TripReceiver] to redraw.
 */
class ActiveTripController(
    private val context: Context,
    private val strings: () -> AppStrings,
) {
    private val prefs = context.getSharedPreferences("nanartravel_trip", Context.MODE_PRIVATE)
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val missedStore = TripMissStore(prefs)

    private val _active = MutableStateFlow(prefs.getString(KEY_JOURNEY, null)?.let(JourneyCodec::decode))
    /** The started trip, or null. Survives the app being closed. */
    val active: StateFlow<Journey?> = _active.asStateFlow()

    private val _missed = MutableStateFlow(_active.value?.let(missedStore::restore))
    val missed: StateFlow<TripMiss?> = _missed.asStateFlow()

    /** The phone's last position on this trip, from [TripTrackingService]. */
    @Volatile
    var position: GeoPoint? = null

    /** True while [TripTrackingService] runs. */
    @Volatile
    var tracking: Boolean = false

    fun start(journey: Journey) {
        clearMissed()
        show(journey, LocalDateTime.now())
        TripTrackingService.start(context)
    }

    fun stop() {
        TripTrackingService.stop(context)
        alarmManager.cancel(TripIntents.tick(context))
        NotificationManagerCompat.from(context).cancel(TripNotifications.NOTIFICATION_ID)
        clearMissed()
        prefs.edit().remove(KEY_JOURNEY).apply()
        _active.value = null
        position = null
    }

    /** Shows [journey] as it stands at [now], with live times if the caller found them, and arms the next update. */
    @Synchronized
    fun show(journey: Journey, now: LocalDateTime) {
        val live = TripLive.of(journey, now, position, tracking, _missed.value)
        if (live.step.kind == TripStepKind.ARRIVED) {
            stop()
            TripNotifications.showArrived(context, live, strings())
            return
        }
        prefs.edit().putString(KEY_JOURNEY, JourneyCodec.encode(journey)).apply()
        _active.value = journey
        TripNotifications.show(context, live, strings(), actions(journey))
        live.step.nextEventAt?.let { arm(it.plusSeconds(5)) }
    }

    /** Redraws the started trip without asking the network: for a new position or the minute changing. */
    fun refresh(now: LocalDateTime = LocalDateTime.now()) {
        _active.value?.let { show(it, now) }
    }

    /** The notification as it stands, for [TripTrackingService] to start in the foreground with. */
    fun notification(now: LocalDateTime = LocalDateTime.now()): Notification? = _active.value?.let { journey ->
        val live = TripLive.of(journey, now, position, tracking, _missed.value)
        TripNotifications.build(context, live, strings(), actions(journey))
    }

    fun markMissed(miss: TripMiss) {
        _missed.value = miss
        missedStore.save(miss)
        _active.value?.let { TripMissedNotifications.alert(context, miss, strings(), actions(it)) }
        refresh()
    }

    fun clearMissed() {
        if (_missed.value == null) return
        _missed.value = null
        missedStore.clear()
        TripMissedNotifications.cancelAlert(context)
    }

    /** "Take this trip" on a missed ride: the trip the planner found becomes the started trip. */
    fun takeAlternative() {
        _missed.value?.alternative?.let(::start)
    }

    private fun actions(journey: Journey): TripActions {
        val origin = _missed.value?.alternative?.from ?: position?.let(::here) ?: journey.from
        return TripIntents.actions(context, origin, journey.to)
    }

    private fun here(point: GeoPoint) = Station(
        id = Station.CURRENT_LOCATION_ID,
        name = strings().currentLocation,
        shortName = strings().currentLocation,
        location = point,
        isCurrentLocation = true,
    )

    private fun arm(at: LocalDateTime) {
        val atMs = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (exact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, TripIntents.tick(context))
                return
            }
        } catch (_: SecurityException) {
            // Revoked just after the check: an inexact alarm still updates the trip, a little late.
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, TripIntents.tick(context))
    }

    private companion object {
        const val KEY_JOURNEY = "journey"
    }
}
