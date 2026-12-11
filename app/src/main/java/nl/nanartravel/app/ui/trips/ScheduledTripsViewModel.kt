package nl.nanartravel.app.ui.trips

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.nanartravel.app.alerts.PlatformNotifier
import nl.nanartravel.app.alerts.ReminderPlanner
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.data.repository.ScheduledTripRepository
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.map.VehicleFix
import nl.nanartravel.app.util.nlNow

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
    /** The trip in progress with its latest live times, as its notification shows it. */
    val activeJourney: Journey? = null,
    /** Asks the sources for this journey's times now. Null when they had no answer. */
    val refreshJourney: (suspend (Journey, JourneyOptions) -> Journey?)? = null,
    val onStartTrip: (Journey) -> Unit = {},
    val onStopTrip: () -> Unit = {},
    val loadTrainComposition: (suspend (String) -> TrainDetails?)? = null,
    /** Where NS trains are right now, by train number. Empty when the feed gave no answer. */
    val loadVehicles: (suspend () -> Map<String, VehicleFix>)? = null,
    /** The track of a train that came without one, for the map. Null when there is none to be had. */
    val loadLegShape: (suspend (nl.nanartravel.app.data.model.JourneyLeg) -> List<nl.nanartravel.app.data.model.GeoPoint>?)? = null,
    val loadStationFacilities: (suspend (nl.nanartravel.app.data.model.Station) -> nl.nanartravel.app.data.model.StationFacilities?)? = null,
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
        notifier.showReminder(ReminderPlanner.previewMessage(journey, nlNow(), strings()))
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
