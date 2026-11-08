package nl.nanartravel.app.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.i18n.stringsFor

/**
 * Posts a reminder when its alarm fires. Also re-arms all alarms after anything that clears or shifts
 * them: a reboot, a clock or time zone change, or the exact-alarm permission being granted.
 */
class DepartureReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as NanartravelApplication).container
        val pendingResult = goAsync()
        container.appScope.launch {
            try {
                if (intent.action == ACTION_FIRE) {
                    fire(container, intent)
                } else {
                    container.scheduledTrips.resyncAlarms()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun fire(container: AppContainer, intent: Intent) {
        // The alarms stay armed while the setting is off, so turning it back on needs no re-planning.
        if (!container.settings.departureRemindersEnabled.value) return
        val tripId = intent.getLongExtra(EXTRA_TRIP_ID, -1)
        val trip = container.scheduledTrips.find(tripId) ?: return
        val journey = liveVersionOf(trip.journey, container) ?: trip.journey
        val now = LocalDateTime.now()
        val strings = stringsFor(container.settings.language.value)
        val message = when (intent.getStringExtra(EXTRA_KIND)) {
            ReminderKind.TRANSFER.name -> ReminderPlanner.transferMessage(
                journey,
                trip.id,
                intent.getIntExtra(EXTRA_TRANSFER_INDEX, 0),
                now,
                strings,
            )
            else -> ReminderPlanner.departureMessage(journey, trip.id, now, strings)
        }
        message?.let(container.notifier::showReminder)
    }

    /**
     * The saved trip with today's delays and platforms, or null without a quick answer. A broadcast only gets about
     * ten seconds, and a reminder with the saved times beats a reminder that never comes.
     */
    private suspend fun liveVersionOf(journey: Journey, container: AppContainer): Journey? =
        withTimeoutOrNull(LIVE_CHECK_TIMEOUT_MS) {
            runInterruptible(Dispatchers.IO) {
                // A searched stop or address is only known for one session.
                listOf(journey.from, journey.to)
                    .filter { container.transit.station(it.id) == null }
                    .forEach(container.transit::registerDynamicStation)
                container.planner.refreshed(journey)
            }
        }

    companion object {
        const val ACTION_FIRE = "nl.nanartravel.app.action.FIRE_REMINDER"
        const val EXTRA_TRIP_ID = "trip_id"
        const val EXTRA_KIND = "kind"
        const val EXTRA_TRANSFER_INDEX = "transfer_index"
        private const val LIVE_CHECK_TIMEOUT_MS = 7_000L
    }
}
