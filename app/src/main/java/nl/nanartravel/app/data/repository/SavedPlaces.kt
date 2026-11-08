package nl.nanartravel.app.data.repository

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Station

/** Where [SavedPlaces] keeps its strings. An interface, so tests need no Android. */
interface PlaceStore {
    fun read(key: String): String?
    fun write(key: String, value: String?)
}

class SharedPrefsPlaceStore(context: Context) : PlaceStore {
    private val prefs = context.getSharedPreferences("nanartravel_places", Context.MODE_PRIVATE)
    override fun read(key: String): String? = prefs.getString(key, null)
    override fun write(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
}

/**
 * Home, Work and the places picked most recently, so a regular trip is one tap. Stored as whole stations, because a
 * searched stop or address is not known to the app after a restart.
 */
class SavedPlaces(private val store: PlaceStore) {
    private val _home = MutableStateFlow(load(KEY_HOME))
    val home: StateFlow<Station?> = _home.asStateFlow()

    private val _work = MutableStateFlow(load(KEY_WORK))
    val work: StateFlow<Station?> = _work.asStateFlow()

    private val _recent = MutableStateFlow(loadList())
    val recent: StateFlow<List<Station>> = _recent.asStateFlow()

    fun setHome(station: Station?) = save(KEY_HOME, station, _home)

    fun setWork(station: Station?) = save(KEY_WORK, station, _work)

    /** Newest first, without doubles. The GPS position changes all the time, so it is never remembered. */
    fun remember(station: Station) {
        if (station.isCurrentLocation) return
        val updated = (listOf(station) + _recent.value.filterNot { it.id == station.id }).take(MAX_RECENT)
        _recent.value = updated
        store.write(KEY_RECENT, updated.joinToString(SEPARATOR) { JourneyCodec.encodeStation(it) })
    }

    private fun save(key: String, station: Station?, flow: MutableStateFlow<Station?>) {
        val kept = station?.takeUnless { it.isCurrentLocation }
        flow.value = kept
        store.write(key, kept?.let(JourneyCodec::encodeStation))
    }

    private fun load(key: String): Station? = store.read(key)?.let(JourneyCodec::decodeStation)

    private fun loadList(): List<Station> =
        store.read(KEY_RECENT)?.split(SEPARATOR)?.mapNotNull(JourneyCodec::decodeStation).orEmpty()

    private companion object {
        const val KEY_HOME = "home"
        const val KEY_WORK = "work"
        const val KEY_RECENT = "recent"
        const val MAX_RECENT = 5
        // Station JSON never contains a line break.
        const val SEPARATOR = "\n"
    }
}
