package nl.nanartravel.app.alerts

import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.SavedRouteRepository
import nl.nanartravel.app.data.repository.TransitRepository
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
    private val scope: CoroutineScope,
    private val now: () -> LocalDateTime = LocalDateTime::now,
    private val settings: nl.nanartravel.app.data.repository.SettingsRepository? = null,
) {
    private val _activeAlert = MutableStateFlow<PlatformAlert?>(null)
    val activeAlert: StateFlow<PlatformAlert?> = _activeAlert.asStateFlow()

    private val notifiedKeys: MutableSet<String> by lazy { settings?.notifiedAlertKeys().orEmpty().toMutableSet() }

    /** Runs until cancelled, so the caller decides when watching makes sense. */
    suspend fun watch() {
        combine(savedRoutes.routes, tickerFlow(60_000, now)) { routes, time ->
            routes.filter { it.platformAlerts } to time
        }.collect { (routes, time) -> check(routes, time) }
    }

    internal fun check(routes: List<SavedRoute>, time: LocalDateTime) {
        _activeAlert.value?.let { shown -> if (!shown.departsAt.isAfter(time)) dismiss() }
        if (settings?.platformChangeAlertsEnabled?.value == false) return
        for (route in routes) {
            val journey = transit.nextJourney(route.from.id, route.to.id, time) ?: continue
            checkJourney(route.label, journey, time)
        }
    }

    /** Announces a changed platform on [journey] within the next 90 minutes, once per train and stop. */
    fun checkJourney(label: String, journey: Journey, time: LocalDateTime) {
        if (settings?.platformChangeAlertsEnabled?.value == false) return
        val leg = journey.transitLegs.firstOrNull {
            it.departurePlatformChanged && Duration.between(time, it.actualDeparture).toMinutes() in 0..90
        } ?: return
        val key = "${leg.tripId}@${leg.from.id}"
        if (!notifiedKeys.add(key)) return
        settings?.setNotifiedAlertKeys(notifiedKeys.toList().takeLast(MAX_REMEMBERED_ALERTS))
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

    /** Demo helper: fakes a platform change on the next journey of the first alert-enabled route. */
    fun simulate() {
        scope.launch {
            val routes = savedRoutes.routes.first()
            val route = routes.firstOrNull { it.platformAlerts } ?: routes.firstOrNull() ?: return@launch
            val time = now()
            val leg = transit.nextJourney(route.from.id, route.to.id, time)?.transitLegs?.firstOrNull()
                ?: return@launch
            val old = leg.departurePlatform ?: return@launch
            raise(
                PlatformAlert(
                    key = "sim-${leg.tripId}-${System.currentTimeMillis()}",
                    routeLabel = route.label,
                    lineName = leg.lineName,
                    direction = leg.direction,
                    stationName = leg.from.name,
                    time = leg.plannedDeparture,
                    oldPlatform = old,
                    newPlatform = MockTransitRepository.alternativePlatform(old),
                ),
            )
        }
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
