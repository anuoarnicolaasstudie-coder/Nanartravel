package nl.nanartravel.app.alerts

import android.app.AlarmManager
import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.i18n.AppStrings

/**
 * A trip the traveller started: one Live Update that shows where they are on the journey and what to do next. It runs
 * on the timetable and live times: an alarm wakes [TripReceiver] when a step ends, when a ride has just left and when
 * the times are due a check ([TripSchedule.nextWake]). [TripTrackingService] adds the phone's position only while that
 * is worth its battery ([TripSchedule.need]).
 */
class ActiveTripController(
    private val context: Context,
    private val strings: () -> AppStrings,
) {
    internal var alightingRemindersEnabled: () -> Boolean = {
        (context.applicationContext as? NanartravelApplication)?.container?.settings?.alightingRemindersEnabled?.value
            ?: true
    }
    private val prefs = context.getSharedPreferences("nanartravel_trip", Context.MODE_PRIVATE)
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val missedStore = TripMissStore(prefs)

    private val _active = MutableStateFlow(prefs.getString(KEY_JOURNEY, null)?.let(JourneyCodec::decode))
    /** The started trip, or null. Survives the app being closed. */
    val active: StateFlow<Journey?> = _active.asStateFlow()

    private var lastPersistedJourney: Journey? = _active.value

    private val _missed = MutableStateFlow(_active.value?.let(missedStore::restore))
    val missed: StateFlow<TripMiss?> = _missed.asStateFlow()

    internal val memory = TripMemory(prefs)

    private val _pulse = MutableStateFlow(0L)
    /** Changes at every redraw: [TripTrackingService] then looks again at what the trip needs from it. */
    val pulse: StateFlow<Long> = _pulse.asStateFlow()

    fun start(journey: Journey) {
        clearMissed()
        TripNotifications.cancelAlighting(context)
        memory.clear()
        memory.startTrip(journey.id)
        // Planned a moment ago: its times are as fresh as they get.
        memory.checkedAt = LocalDateTime.now()
        show(journey, LocalDateTime.now())
        TripTrackingService.start(context)
    }

    fun stop() {
        TripTrackingService.stop(context)
        alarmManager.cancel(TripIntents.tick(context))
        NotificationManagerCompat.from(context).cancel(TripNotifications.NOTIFICATION_ID)
        TripNotifications.cancelAlighting(context)
        clearMissed()
        prefs.edit().remove(KEY_JOURNEY).apply()
        lastPersistedJourney = null
        _active.value = null
        memory.clear()
    }

    /** Reacts when the user flips the get-off reminder toggle during an active trip. */
    fun onAlightingPreferenceChanged(enabled: Boolean) {
        if (!enabled) TripNotifications.cancelAlighting(context)
        refresh()
    }

    /** [show] with times that just came from the source. */
    fun showLive(journey: Journey, now: LocalDateTime) {
        memory.checkedAt = now
        show(journey, now)
    }

    /** Shows [journey] as it stands at [now], with live times if the caller found them, and arms the next update. */
    @Synchronized
    fun show(journey: Journey, now: LocalDateTime) {
        val live = TripLive.of(journey, now, memory.positionAt(now), _missed.value, memory.checkedAt)
        if (live.step.kind == TripStepKind.ARRIVED) {
            stop()
            TripNotifications.showArrived(context, live, strings())
            return
        }
        if (journey != lastPersistedJourney) {
            prefs.edit().putString(KEY_JOURNEY, JourneyCodec.encode(journey)).apply()
            lastPersistedJourney = journey
        }
        _active.value = journey
        val s = strings()
        TripNotifications.show(context, live, s, actions(journey))
        val alightingEnabled = alightingRemindersEnabled()
        val tripKey = memory.tripKeyFor(journey.id)
        AlightingReminders.evaluate(
            journey = journey,
            now = now,
            position = memory.accuratePositionAt(now),
            enabled = alightingEnabled,
            tripKey = tripKey,
            alertedKeys = memory.alertedAlighting,
            missedRideTripId = _missed.value?.ride?.tripId,
        )?.let { trigger ->
            memory.markAlightingAlerted(trigger.dedupKey)
            TripNotifications.showAlighting(context, trigger, s)
        }
        arm(
            TripSchedule.nextWake(
                journey = journey,
                step = live.step,
                now = now,
                alightingRemindersEnabled = alightingEnabled,
                tripKey = tripKey,
                alertedAlighting = memory.alertedAlighting,
            ),
        )
        _pulse.value = _pulse.value + 1
    }

    /** Redraws the started trip without asking the network: for a new position or the minute changing. */
    fun refresh(now: LocalDateTime = LocalDateTime.now()) {
        _active.value?.let { show(it, now) }
    }

    /** The notification as it stands, for [TripTrackingService] to start in the foreground with. */
    fun notification(now: LocalDateTime = LocalDateTime.now()): Notification? = _active.value?.let { journey ->
        val live = TripLive.of(journey, now, memory.positionAt(now), _missed.value, memory.checkedAt)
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

    /** "I'm on it" on a missed ride: the alert was wrong, and this ride is not checked again. */
    fun dismissMissed() {
        _missed.value?.let { memory.settle(it.ride.tripId) }
        clearMissed()
        refresh()
    }

    /** "Take this trip" on a missed ride: the trip the planner found becomes the started trip. */
    fun takeAlternative() {
        _missed.value?.alternative?.let(::start)
    }

    private fun actions(journey: Journey): TripActions {
        val origin = _missed.value?.alternative?.from ?: memory.lastPosition?.let(::here) ?: journey.from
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
        val exact = alarmManager.canScheduleExactAlarms()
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
