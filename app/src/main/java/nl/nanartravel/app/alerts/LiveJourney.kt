package nl.nanartravel.app.alerts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.model.Journey

private const val LIVE_CHECK_TIMEOUT_MS = 7_000L

/**
 * The saved journey with today's delays and platforms, or null without a quick answer. A broadcast only gets about ten
 * seconds, and a notification with the saved times beats one that never comes.
 */
internal suspend fun liveVersionOf(journey: Journey, container: AppContainer): Journey? =
    withTimeoutOrNull(LIVE_CHECK_TIMEOUT_MS) {
        runInterruptible(Dispatchers.IO) {
            // A searched stop or address is only known for one session.
            listOf(journey.from, journey.to)
                .filter { container.transit.station(it.id) == null }
                .forEach(container.transit::registerDynamicStation)
            container.planner.refreshed(journey)
        }
    }
