package nl.nanartravel.app.data.repository

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station

/** Serializable model for a saved Home or Work place. */
@Immutable
data class SavedPlace(
    val name: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val id: String = "saved_${name.hashCode().toUInt().toString(16)}",
    val isBusStop: Boolean = false,
    val isAddress: Boolean = true,
    val stopCode: String? = null,
    val nsCode: String? = null,
) {
    fun toStation(): Station = Station(
        id = id,
        name = if (subtitle.isNotBlank() && !name.contains(subtitle)) "$name, $subtitle" else name,
        shortName = name.substringBefore(",").trim(),
        location = GeoPoint(latitude, longitude),
        isBusStop = isBusStop,
        isAddress = isAddress,
        stopCode = stopCode,
        nsCode = nsCode,
    )
}

fun Station.toSavedPlace(defaultSubtitle: String = ""): SavedPlace = SavedPlace(
    id = id,
    name = name,
    subtitle = name.substringAfter(", ", defaultSubtitle),
    latitude = location?.lat ?: 0.0,
    longitude = location?.lng ?: 0.0,
    isBusStop = isBusStop,
    isAddress = isAddress,
    stopCode = stopCode,
    nsCode = nsCode,
)

/** Converts a live GPS station into a permanent saved address station for Home or Work. */
fun Station.asSavedPlaceStation(slotKey: String): Station {
    if (!isCurrentLocation) return this
    val resolvedName = name.substringAfter(" • ", name).ifBlank { shortName }
    return Station(
        id = "saved_place_${slotKey.lowercase()}",
        name = resolvedName,
        shortName = shortName.ifBlank { resolvedName.substringBefore(",").trim() },
        location = location,
        isAddress = true,
        isCurrentLocation = false,
    )
}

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

    private val _recent = MutableStateFlow(loadPlaceList(KEY_RECENT))
    val recent: StateFlow<List<Station>> = _recent.asStateFlow()

    private val _extraPlaces = MutableStateFlow(loadPlaceList(KEY_EXTRA))
    val extraPlaces: StateFlow<List<Station>> = _extraPlaces.asStateFlow()

    fun setHome(station: Station?) = save(KEY_HOME, station, _home)

    fun setWork(station: Station?) = save(KEY_WORK, station, _work)

    fun saveHomePlace(place: SavedPlace?) = setHome(place?.toStation())

    fun saveWorkPlace(place: SavedPlace?) = setWork(place?.toStation())

    fun addExtraPlace(station: Station) {
        val kept = resolveExtraStation(station)
        val updated = _extraPlaces.value.filterNot { it.id == kept.id } + kept
        _extraPlaces.value = updated
        persistPlaceList(KEY_EXTRA, updated)
    }

    fun updateExtraPlace(index: Int, station: Station) {
        val current = _extraPlaces.value
        if (index !in current.indices) return
        val kept = resolveExtraStation(station)
        val updated = current.mapIndexedNotNull { i, item ->
            when {
                i == index -> kept
                item.id == kept.id -> null
                else -> item
            }
        }
        _extraPlaces.value = updated
        persistPlaceList(KEY_EXTRA, updated)
    }

    fun removeExtraPlace(stationId: String) {
        val updated = _extraPlaces.value.filterNot { it.id == stationId }
        _extraPlaces.value = updated
        persistPlaceList(KEY_EXTRA, updated)
    }

    /** Newest first, without doubles. The GPS position changes all the time, so it is never remembered. */
    fun remember(station: Station) {
        if (station.isCurrentLocation) return
        val updated = (listOf(station) + _recent.value.filterNot { it.id == station.id }).take(MAX_RECENT)
        _recent.value = updated
        persistPlaceList(KEY_RECENT, updated)
    }

    private fun resolveExtraStation(station: Station): Station =
        if (station.isCurrentLocation) station.asSavedPlaceStation("extra_${System.currentTimeMillis()}") else station

    private fun save(key: String, station: Station?, flow: MutableStateFlow<Station?>) {
        val kept = station?.takeUnless { it.isCurrentLocation }
        flow.value = kept
        store.write(key, kept?.let(JourneyCodec::encodeStation))
    }

    private fun load(key: String): Station? = store.read(key)?.let(JourneyCodec::decodeStation)

    private fun loadPlaceList(key: String): List<Station> =
        store.read(key)?.split(SEPARATOR)?.mapNotNull(JourneyCodec::decodeStation).orEmpty()

    private fun persistPlaceList(key: String, list: List<Station>) {
        store.write(key, if (list.isEmpty()) null else list.joinToString(SEPARATOR) { JourneyCodec.encodeStation(it) })
    }

    private companion object {
        const val KEY_HOME = "home"
        const val KEY_WORK = "work"
        const val KEY_RECENT = "recent"
        const val KEY_EXTRA = "extra"
        const val MAX_RECENT = 5
        // Station JSON never contains a line break.
        const val SEPARATOR = "\n"
    }
}
