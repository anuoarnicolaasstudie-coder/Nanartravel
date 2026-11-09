package nl.nanartravel.app.ui.trips

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.LocalDateTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.nanartravel.app.alerts.PlatformNotifier
import nl.nanartravel.app.alerts.ReminderPlanner
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.data.repository.ScheduledTripRepository
import nl.nanartravel.app.ui.i18n.AppStrings

/** What the journey sheet needs to save a trip and set its reminders, from whichever tab it opens in. */
@Immutable
data class JourneyTripControls(
    val trips: List<ScheduledTrip> = emptyList(),
    val onToggleSaved: (Journey) -> Unit = {},
    val onSetReminder: (Journey, Int?) -> Unit = { _, _ -> },
    val onSetTransferAlerts: (Journey, Boolean) -> Unit = { _, _ -> },
    val onTestReminder: (Journey) -> Unit = {},
    /** The journey of the trip in progress, if any. */
    val activeJourneyId: String? = null,
    val onStartTrip: (Journey) -> Unit = {},
    val onStopTrip: () -> Unit = {},
    val loadTrainComposition: (suspend (String) -> TrainDetails?)? = null,
    val loadVehiclePositions: (suspend () -> Map<String, nl.nanartravel.app.data.model.GeoPoint>)? = null,
    val loadVehicleHeadings: (suspend () -> Map<String, Float>)? = null,
    val loadStationFacilities: (suspend (nl.nanartravel.app.data.model.Station) -> nl.nanartravel.app.data.model.StationFacilities?)? = null,
    val simulatedRouteProgress: kotlinx.coroutines.flow.Flow<Float>? = null,
) {
    fun tripFor(journey: Journey): ScheduledTrip? = trips.firstOrNull { it.journey.id == journey.id }
}

class ScheduledTripsViewModel(
    private val repository: ScheduledTripRepository,
    private val notifier: PlatformNotifier,
    private val strings: () -> AppStrings,
) : ViewModel() {

    val trips: StateFlow<List<ScheduledTrip>> = repository.trips.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun toggleSaved(journey: Journey) {
        viewModelScope.launch { repository.toggleSaved(journey) }
    }

    fun setReminder(journey: Journey, minutes: Int?) {
        viewModelScope.launch { repository.setReminder(journey, minutes) }
    }

    fun setTransferAlerts(journey: Journey, enabled: Boolean) {
        viewModelScope.launch { repository.setTransferAlerts(journey, enabled) }
    }

    fun delete(trip: ScheduledTrip) {
        viewModelScope.launch { repository.delete(trip.id) }
    }

    /** "Test vertrek-herinnering": shows the real notification for this journey straight away. */
    fun testReminder(journey: Journey) {
        notifier.showReminder(ReminderPlanner.previewMessage(journey, LocalDateTime.now(), strings()))
    }

    /**
     * Streams a smooth 0..1 interpolation fraction along a route polyline (~60-second loop) so the 3D
     * tilted camera chase (`tilt = 60f`, `zoom = 17.5f`) and `flat = true` directional marker rotation
     * can be previewed on any journey (e.g. Utrecht Centraal → Eindhoven / Sittard) when live GPS is absent.
     */
    fun simulatedRouteProgressFlow(stepMs: Long = 1_200L, stepsPerCycle: Int = 50): kotlinx.coroutines.flow.Flow<Float> =
        kotlinx.coroutines.flow.flow {
            var tick = 0
            while (true) {
                emit((tick % stepsPerCycle).toFloat() / stepsPerCycle.toFloat())
                kotlinx.coroutines.delay(stepMs)
                tick++
            }
        }

    class Factory(
        private val repository: ScheduledTripRepository,
        private val notifier: PlatformNotifier,
        private val strings: () -> AppStrings,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ScheduledTripsViewModel(repository, notifier, strings) as T
    }
}
