package nl.nanartravel.app.alerts

import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.SavedRouteRepository
import nl.nanartravel.app.data.repository.TransitRepository
import nl.nanartravel.app.util.nlNow
import nl.nanartravel.app.util.tickerFlow

data class PlatformAlert(
    val key: String,
    val routeLabel: String,
    val lineName: String,
    val direction: String,
    val stationName: String,
    val time: LocalDateTime,
    val oldPlatform: String,
    val newPlatform: String,
    /** When the train actually leaves. After this the banner has nothing left to say. */
    val departsAt: LocalDateTime = time,
)

/**
 * Watches saved routes that have "Spoorwijziging alerts" enabled. When the next journey on such a
 * route gets a changed departure platform, it raises an in-app banner ([activeAlert]) and posts an
 * Android notification (once per trip).
 */
class PlatformAlertWatcher(
    private val transit: TransitRepository,
    private val savedRoutes: SavedRouteRepository,
    private val notifier: PlatformNotifier,
    private val now: () -> LocalDateTime = ::nlNow,
    private val settings: nl.nanartravel.app.data.repository.SettingsRepository? = null,
    private val planner: JourneyPlanner = JourneyPlanner(transit),
) {
    private val _activeAlert = MutableStateFlow<PlatformAlert?>(null)
    val activeAlert: StateFlow<PlatformAlert?> = _activeAlert.asStateFlow()

    /**
     * In the order they were announced, so the oldest are the ones forgotten. Only touched under [keysLock]: the
     * watcher in the app and the background check can run at the same moment.
     */
    private val notifiedKeys: LinkedHashSet<String> by lazy { LinkedHashSet(settings?.notifiedAlertKeys().orEmpty()) }
    private val keysLock = Any()

    /** Runs until cancelled, so the caller decides when watching makes sense. */
    suspend fun watch() {
        combine(savedRoutes.routes, tickerFlow(60_000, now)) { routes, time ->
            routes.filter { it.platformAlerts } to time
        }.collect { (routes, time) -> check(routes, time) }
    }

    /** Waits for fresh times: a platform change that is not known yet is the whole point of looking. */
    internal suspend fun check(routes: List<SavedRoute>, time: LocalDateTime) {
        _activeAlert.value?.let { shown -> if (!shown.departsAt.isAfter(time)) dismiss() }
        if (settings?.platformChangeAlertsEnabled?.value == false || routes.isEmpty()) return
        val options = JourneyOptions(
            walkingSpeed = settings?.defaultWalkingSpeed?.value ?: JourneyOptions.Default.walkingSpeed,
        )
        val results = coroutineScope {
            routes.map { route ->
                async { route to planner.fetchNext(route.from.id, route.to.id, time, options) }
            }.awaitAll()
        }
        for ((route, journey) in results) {
            if (journey != null) checkJourney(route.label, journey, time)
        }
    }

    /** True the first time [key] is seen. Remembers it across restarts, and forgets the oldest beyond the limit. */
    private fun isNewAlert(key: String): Boolean = synchronized(keysLock) {
        if (!notifiedKeys.add(key)) return false
        while (notifiedKeys.size > MAX_REMEMBERED_ALERTS) notifiedKeys.remove(notifiedKeys.first())
        settings?.setNotifiedAlertKeys(notifiedKeys.toList())
        true
    }

    /** Announces a changed platform on [journey] within the next 90 minutes, once per train and stop. */
    fun checkJourney(label: String, journey: Journey, time: LocalDateTime) {
        if (settings?.platformChangeAlertsEnabled?.value == false) return
        val leg = journey.transitLegs.firstOrNull {
            it.departurePlatformChanged && Duration.between(time, it.actualDeparture).toMinutes() in 0..90
        } ?: return
        val key = "${leg.tripId}@${leg.from.id}"
        if (!isNewAlert(key)) return
        raise(
            PlatformAlert(
                key = key,
                routeLabel = label,
                lineName = leg.lineName,
                direction = leg.direction,
                stationName = leg.from.name,
                time = leg.plannedDeparture,
                oldPlatform = leg.plannedDeparturePlatform.orEmpty(),
                newPlatform = leg.departurePlatform.orEmpty(),
                departsAt = leg.actualDeparture,
            ),
        )
    }

    fun dismiss() {
        _activeAlert.value = null
    }

    private fun raise(alert: PlatformAlert) {
        _activeAlert.value = alert
        notifier.show(alert)
    }

    private companion object {
        const val MAX_REMEMBERED_ALERTS = 100
    }
}
