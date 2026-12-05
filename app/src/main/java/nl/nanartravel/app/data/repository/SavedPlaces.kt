package nl.nanartravel.app.data.repository

import android.content.Context
import androidx.compose.runtime.Immutable
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station

/** Returns the traveller's custom name for this place when set, otherwise [Station.shortName]. */
fun Station.displayName(placeLabels: Map<String, String>): String =
    placeLabels[id]?.trim()?.takeIf { it.isNotEmpty() } ?: shortName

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
    val customName: String? = null,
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
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.commit()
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

    private val _placeLabels = MutableStateFlow(loadLabels())
    val placeLabels: StateFlow<Map<String, String>> = _placeLabels.asStateFlow()

    fun displayNameFor(station: Station): String = station.displayName(_placeLabels.value)

    fun setHome(station: Station?, customName: String? = null) {
        val previousId = _home.value?.id
        save(KEY_HOME, station, _home)
        val kept = _home.value
        if (previousId != null && previousId != kept?.id) pruneLabelIfUnused(previousId)
        if (kept != null && customName != null) updateLabel(kept.id, customName)
    }

    fun setWork(station: Station?, customName: String? = null) {
        val previousId = _work.value?.id
        save(KEY_WORK, station, _work)
        val kept = _work.value
        if (previousId != null && previousId != kept?.id) pruneLabelIfUnused(previousId)
        if (kept != null && customName != null) updateLabel(kept.id, customName)
    }

    fun saveHomePlace(place: SavedPlace?) = setHome(place?.toStation(), place?.customName)

    fun saveWorkPlace(place: SavedPlace?) = setWork(place?.toStation(), place?.customName)

    fun addExtraPlace(station: Station, customName: String? = null) {
        val kept = resolveExtraStation(station)
        val updated = _extraPlaces.value.filterNot { it.id == kept.id } + kept
        _extraPlaces.value = updated
        persistPlaceList(KEY_EXTRA, updated)
        if (customName != null) updateLabel(kept.id, customName)
    }

    fun updateExtraPlace(index: Int, station: Station, customName: String? = null) {
        val current = _extraPlaces.value
        if (index !in current.indices) return
        val previousId = current[index].id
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
        if (previousId != kept.id) pruneLabelIfUnused(previousId)
        if (customName != null) updateLabel(kept.id, customName)
    }

    fun renamePlace(stationId: String, customName: String?) {
        updateLabel(stationId, customName)
    }

    fun removeExtraPlace(stationId: String) {
        val updated = _extraPlaces.value.filterNot { it.id == stationId }
        _extraPlaces.value = updated
        persistPlaceList(KEY_EXTRA, updated)
        pruneLabelIfUnused(stationId)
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

    private fun pruneLabelIfUnused(stationId: String) {
        val stillUsed = _home.value?.id == stationId ||
            _work.value?.id == stationId ||
            _extraPlaces.value.any { it.id == stationId }
        if (!stillUsed && _placeLabels.value.containsKey(stationId)) {
            val updated = _placeLabels.value - stationId
            _placeLabels.value = updated
            persistLabels(updated)
        }
    }

    private fun updateLabel(stationId: String, customName: String?) {
        val trimmed = customName?.trim().orEmpty()
        val current = _placeLabels.value
        val updated = if (trimmed.isEmpty()) current - stationId else current + (stationId to trimmed)
        if (updated != current) {
            _placeLabels.value = updated
            persistLabels(updated)
        }
    }

    private fun loadLabels(): Map<String, String> {
        val raw = store.read(KEY_LABELS) ?: return emptyMap()
        return runCatching {
            val obj = JsonParser.parseString(raw).takeIf { it.isJsonObject }?.asJsonObject ?: return emptyMap()
            buildMap {
                for ((k, v) in obj.entrySet()) {
                    val key = k.trim()
                    val value = if (v.isJsonPrimitive) v.asString.trim() else ""
                    if (key.isNotEmpty() && value.isNotEmpty()) put(key, value)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun persistLabels(labels: Map<String, String>) {
        if (labels.isEmpty()) {
            store.write(KEY_LABELS, null)
            return
        }
        val obj = JsonObject()
        labels.forEach { (k, v) -> obj.addProperty(k, v) }
        store.write(KEY_LABELS, obj.toString())
    }

    private companion object {
        const val KEY_HOME = "home"
        const val KEY_WORK = "work"
        const val KEY_RECENT = "recent"
        const val KEY_EXTRA = "extra"
        const val KEY_LABELS = "place_labels"
        const val MAX_RECENT = 5
        // Station JSON never contains a line break.
        const val SEPARATOR = "\n"
    }
}
