package nl.nanartravel.app.ui.planner

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.location.LocationTracker
import nl.nanartravel.app.data.model.Station

/** Coordinates initial GPS auto-start, manual GPS selection, and place-picker GPS fills for [PlannerViewModel]. */
internal class PlannerLocationController(
    private val scope: CoroutineScope,
    private val locationTracker: LocationTracker?,
    private val defaultFrom: Station,
    private val defaultTo: Station,
    private val startAtLocationEnabled: () -> Boolean,
    private val locationLabel: () -> String,
    private val currentEnds: () -> Pair<Station, Station>,
    private val onStartLocate: (asOrigin: Boolean, clearDestination: Boolean, placeholder: Station) -> Unit,
    private val onApplyPosition: (Station) -> Unit,
    private val onRestoreFallback: (beforeFrom: Station, beforeTo: Station, clearDestination: Boolean) -> Unit,
    private val onSetPlace: (PlaceSlot, Station, String?) -> Unit,
    private val onAddExtraPlace: (Station, String?) -> Unit,
    private val onUpdateExtraPlace: (Int, Station, String?) -> Unit,
) {
    private var startedAtLocation = false
    private var locatingJob: Job? = null

    val isLocating: Boolean
        get() = locatingJob?.isActive == true

    /**
     * The location chip. Shows the phone's last position at once and a new fix after it, like the start does.
     * @param onUnavailable called when there is no position, which leaves the search as it was.
     */
    fun useCurrentLocation(asOrigin: Boolean = true, onUnavailable: () -> Unit = {}) {
        val tracker = locationTracker
        if (tracker == null) {
            onUnavailable()
            return
        }
        locatingJob?.cancel()
        locate(tracker, asOrigin, onUnavailable)
    }

    /** Resolves GPS and stores the resulting address as Home or Work. */
    fun useCurrentLocationForPlace(slot: PlaceSlot, customName: String? = null, onUnavailable: () -> Unit = {}) {
        val labelPrefix = locationLabel()
        scope.launch {
            val resolved = locationTracker?.refreshLocation(labelPrefix)
            if (resolved == null) {
                onUnavailable()
                return@launch
            }
            onSetPlace(slot, resolved, customName)
        }
    }

    /** Resolves GPS and adds or updates a saved extra place. */
    fun useCurrentLocationForExtraPlace(
        editIndex: Int? = null,
        customName: String? = null,
        onUnavailable: () -> Unit = {},
    ) {
        val labelPrefix = locationLabel()
        scope.launch {
            val resolved = locationTracker?.refreshLocation(labelPrefix)
            if (resolved == null) {
                onUnavailable()
                return@launch
            }
            if (editIndex != null) onUpdateExtraPlace(editIndex, resolved, customName) else onAddExtraPlace(resolved, customName)
        }
    }

    /**
     * Opens the search at the GPS position, as the traveller is most likely leaving from where they are. The phone's
     * last position shows at once and a new fix follows. A fix only moves the search when it is somewhere else, so
     * the list does not load twice for the same place. Whatever the traveller picks in the meantime stays.
     *
     * Runs once per app start. [again] is for coming back after a long time away.
     * @param onUnavailable called when no position was found, which puts the search back as it was.
     */
    fun startAtCurrentLocation(again: Boolean = false, onUnavailable: () -> Unit = {}) {
        val tracker = locationTracker ?: return
        if (startedAtLocation && !again) return
        startedAtLocation = true
        if (!startAtLocationEnabled() || !tracker.hasPermission() || isLocating) return
        locate(tracker, asOrigin = true, onUnavailable = onUnavailable, clearDestination = true)
    }

    /** For a start that already says where to go: a reminder or a shortcut. The search is then left alone. */
    fun skipStartAtCurrentLocation() {
        startedAtLocation = true
        cancelLocating()
    }

    fun cancelLocating() {
        locatingJob?.cancel()
        locatingJob = null
    }

    fun refreshIfActive() {
        val tracker = locationTracker ?: return
        val (from, to) = currentEnds()
        if (!from.isCurrentLocation && !to.isCurrentLocation) return
        if (isLocating) return
        val label = locationLabel()
        locatingJob = scope.launch { tracker.refreshLocation(label)?.let(onApplyPosition) }
    }

    /**
     * Puts the GPS position at one end of the search. Until the phone knows where it is, that end is a placeholder
     * and the list shows its loading cards. Without any position the end goes back to what it was.
     */
    private fun locate(
        tracker: LocationTracker,
        asOrigin: Boolean,
        onUnavailable: () -> Unit,
        clearDestination: Boolean = false,
    ) {
        val label = locationLabel()
        val (from, to) = currentEnds()
        val before = if (asOrigin) from else to
        val beforeFrom = from.takeUnless { it.isCurrentLocation || it.isBlank } ?: defaultFrom
        val beforeTo = to.takeUnless { it.isCurrentLocation } ?: defaultTo
        locatingJob = scope.launch {
            if (!before.isCurrentLocation || clearDestination) {
                val placeholder = Station(Station.CURRENT_LOCATION_ID, label, label, isCurrentLocation = true)
                onStartLocate(asOrigin, clearDestination, placeholder)
            }
            val quick = tracker.lastKnown(label)
            if (quick != null) onApplyPosition(quick)
            val fresh = tracker.freshLocation(label)
            when {
                fresh != null -> {
                    val merged = if (quick != null && fresh.isNear(quick) && !fresh.name.contains(" • ") && quick.name.contains(" • ")) {
                        fresh.copy(name = quick.name, shortName = quick.shortName)
                    } else {
                        fresh
                    }
                    onApplyPosition(merged)
                }
                quick == null -> {
                    onRestoreFallback(beforeFrom, beforeTo, clearDestination)
                    onUnavailable()
                }
            }
        }
    }

    private fun Station.isNear(other: Station?): Boolean {
        val here = location ?: return false
        val there = other?.location ?: return false
        return here.distanceMetersTo(there) <= SAME_PLACE_METERS
    }

    private companion object {
        const val SAME_PLACE_METERS = 45.0
    }
}
