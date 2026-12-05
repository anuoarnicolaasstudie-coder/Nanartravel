package nl.nanartravel.app.ui.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.repository.TransitRepository

/** Debounces station search queries across screens, cancelling superseded requests cleanly. */
internal class StationSearchController(
    private val scope: CoroutineScope,
    private val transit: TransitRepository,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    private val minQueryLength: Int = DEFAULT_MIN_LENGTH,
    private val filterResults: (List<Station>) -> List<Station> = { it },
    private val onSearchingChanged: (Boolean) -> Unit,
    private val onResults: (List<Station>) -> Unit,
) {
    private var job: Job? = null

    fun search(query: String) {
        job?.cancel()
        onSearchingChanged(query.trim().length >= minQueryLength)
        job = scope.launch {
            delay(debounceMs)
            val results = filterResults(transit.searchStations(query))
            onResults(results)
        }
    }

    private companion object {
        const val DEFAULT_DEBOUNCE_MS = 250L
        const val DEFAULT_MIN_LENGTH = 2
    }
}
