package nl.nanartravel.app.data.repository

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.local.SavedRouteDao
import nl.nanartravel.app.data.local.SavedRouteEntity
import nl.nanartravel.app.data.model.Station

/** A saved route resolved against the station list. */
@Immutable
data class SavedRoute(
    val id: Long,
    val from: Station,
    val to: Station,
    val pinned: Boolean,
    val platformAlerts: Boolean,
) {
    val label: String = "${from.shortName} → ${to.shortName}"
}

/**
 * @param onStationRestored told about a stored station the app did not know, as a searched stop or address is only
 * known for one session and planning needs to find it again.
 */
class SavedRouteRepository(
    private val dao: SavedRouteDao,
    private val stationLookup: (String) -> Station?,
    private val onStationRestored: (Station) -> Unit = {},
) {
    val routes: Flow<List<SavedRoute>> = dao.observeAll().map { list ->
        list.mapNotNull { e ->
            val from = resolve(e.fromStationId, e.fromStationJson)
            val to = resolve(e.toStationId, e.toStationJson)
            if (from == null || to == null) {
                // Saved before stations were stored. It can never show again, and the row cannot be reached to delete it.
                dao.delete(e.id)
                return@mapNotNull null
            }
            SavedRoute(e.id, from, to, e.pinned, e.platformAlerts)
        }
    }

    private fun resolve(id: String, json: String?): Station? =
        stationLookup(id) ?: json?.let(JourneyCodec::decodeStation)?.also(onStationRestored)

    /** Saves a route; returns false if it already existed (by id or semantically matching endpoints). */
    suspend fun save(
        fromId: String,
        toId: String,
        pinned: Boolean = true,
        platformAlerts: Boolean = false,
    ): Boolean {
        if (fromId == toId || dao.find(fromId, toId) != null) return false
        val fromStation = stationLookup(fromId)
        val toStation = stationLookup(toId)
        if (fromStation != null && toStation != null) {
            if (RouteMatcher.sameEndpoint(fromStation, toStation)) return false
            val existing = routes.first()
            if (existing.any { RouteMatcher.sameRoute(it.from, it.to, fromStation, toStation, bidirectional = false) }) {
                return false
            }
        }
        dao.insert(
            SavedRouteEntity(
                fromStationId = fromId,
                toStationId = toId,
                pinned = pinned,
                platformAlerts = platformAlerts,
                fromStationJson = fromStation?.let(JourneyCodec::encodeStation),
                toStationJson = toStation?.let(JourneyCodec::encodeStation),
            ),
        )
        return true
    }

    suspend fun isSaved(fromId: String, toId: String): Boolean = dao.find(fromId, toId) != null
    suspend fun setPinned(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)
    suspend fun setPlatformAlerts(id: Long, enabled: Boolean) = dao.setPlatformAlerts(id, enabled)
    suspend fun swap(route: SavedRoute) = dao.updateEndpoints(
        id = route.id,
        fromId = route.to.id,
        toId = route.from.id,
        fromJson = JourneyCodec.encodeStation(route.to),
        toJson = JourneyCodec.encodeStation(route.from),
    )
    suspend fun delete(id: Long) = dao.delete(id)
}
