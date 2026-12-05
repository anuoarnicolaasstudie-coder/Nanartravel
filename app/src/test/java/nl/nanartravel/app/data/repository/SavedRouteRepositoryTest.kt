package nl.nanartravel.app.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import nl.nanartravel.app.data.local.SavedRouteDao
import nl.nanartravel.app.data.local.SavedRouteEntity
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeSavedRouteDao : SavedRouteDao {
    private val items = MutableStateFlow<List<SavedRouteEntity>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<SavedRouteEntity>> =
        items.map { list ->
            list.sortedWith(compareByDescending<SavedRouteEntity> { it.pinned }.thenBy { it.createdAt })
        }

    override suspend fun find(fromId: String, toId: String): SavedRouteEntity? =
        items.value.firstOrNull { it.fromStationId == fromId && it.toStationId == toId }

    override suspend fun count(): Int = items.value.size

    override suspend fun insert(route: SavedRouteEntity): Long {
        val id = if (route.id == 0L) nextId++ else route.id
        items.update { it + route.copy(id = id) }
        return id
    }

    override suspend fun setPinned(id: Long, pinned: Boolean) {
        items.update { list -> list.map { if (it.id == id) it.copy(pinned = pinned) else it } }
    }

    override suspend fun setPlatformAlerts(id: Long, enabled: Boolean) {
        items.update { list -> list.map { if (it.id == id) it.copy(platformAlerts = enabled) else it } }
    }

    override suspend fun delete(id: Long) {
        items.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun updateEndpoints(id: Long, fromId: String, toId: String, fromJson: String?, toJson: String?) {
        items.update { list ->
            list.map {
                if (it.id == id) {
                    it.copy(fromStationId = fromId, toStationId = toId, fromStationJson = fromJson, toStationJson = toJson)
                } else {
                    it
                }
            }
        }
    }
}

class SavedRouteRepositoryTest {

    private val transit = MockTransitRepository()

    @Test
    fun supportsPinningAndPlatformAlerts() = runTest {
        val dao = FakeSavedRouteDao()
        val repo = SavedRouteRepository(dao, transit::station)

        repo.save("ut", "ehv", pinned = true, platformAlerts = true)
        repo.save("ehv", "std", pinned = true, platformAlerts = false)
        val initial = repo.routes.first()
        assertEquals(2, initial.size)
        assertEquals("Utrecht CS → Eindhoven CS", initial[0].label)
        assertTrue(initial[0].pinned)
        assertTrue(initial[0].platformAlerts)

        // Toggle platform alerts on Eindhoven CS -> Sittard
        val ehvStd = initial.first { it.from.id == "ehv" && it.to.id == "std" }
        assertFalse(ehvStd.platformAlerts)
        repo.setPlatformAlerts(ehvStd.id, true)
        assertTrue(repo.routes.first().first { it.id == ehvStd.id }.platformAlerts)

        // Unpin Utrecht -> Eindhoven and verify Eindhoven -> Sittard sorts first
        repo.setPinned(initial[0].id, false)
        assertEquals("ehv", repo.routes.first().first().from.id)
    }

    @Test
    fun aRouteToASearchedAddressSurvivesARestart() = runTest {
        val dao = FakeSavedRouteDao()
        val address = Station("adres-1", "Kalverstraat 1, Amsterdam", "Kalverstraat 1", location = GeoPoint(52.37, 4.89), isAddress = true)
        val during = SavedRouteRepository(dao, { id -> if (id == address.id) address else transit.station(id) })
        during.save("ut", address.id)

        // After a restart the search result is gone from memory.
        val restored = mutableListOf<Station>()
        val after = SavedRouteRepository(dao, transit::station, restored::add)
        val route = after.routes.first().single()
        assertEquals(address.name, route.to.name)
        assertTrue(route.to.isAddress)
        assertEquals(listOf(address.id), restored.map { it.id })
    }

    @Test
    fun aRouteThatCanNeverBeShownAgainIsRemoved() = runTest {
        val dao = FakeSavedRouteDao()
        dao.insert(SavedRouteEntity(fromStationId = "ut", toStationId = "gone"))
        val repo = SavedRouteRepository(dao, transit::station)
        assertTrue(repo.routes.first().isEmpty())
        assertEquals(0, dao.count())
    }

    @Test
    fun swapReversesRouteEndpoints() = runTest {
        val dao = FakeSavedRouteDao()
        val repo = SavedRouteRepository(dao, transit::station)
        repo.save("ut", "ehv")
        val initial = repo.routes.first().single()
        assertEquals("ut", initial.from.id)
        assertEquals("ehv", initial.to.id)

        repo.swap(initial)
        val swapped = repo.routes.first().single()
        assertEquals("ehv", swapped.from.id)
        assertEquals("ut", swapped.to.id)
    }

    @Test
    fun rejectsSemanticallyDuplicateAddressRouteUnderDifferentId() = runTest {
        val dao = FakeSavedRouteDao()
        val homePos = GeoPoint(52.0772, 5.1029)
        val savedHome = Station(
            id = "addr_vollenhoven_655",
            name = "Van Vollenhovenlaan 655, Utrecht",
            shortName = "Van Vollenhovenlaan 655",
            location = homePos,
            isAddress = true,
        )
        val gpsHome = Station(
            id = "gps_52077_5103",
            name = "Van Vollenhovenlaan, Utrecht",
            shortName = "Van Vollenhovenlaan, Utrecht",
            location = homePos.offsetBy(120.0, 90.0),
            isAddress = true,
        )
        val work = Station(
            id = "addr_ina_boudier_64",
            name = "Ina Boudier-Bakkerhof 64, Utrecht",
            shortName = "Ina Boudier-Bakkerhof 64",
            location = GeoPoint(52.0851, 5.1342),
            isAddress = true,
        )
        val stations = mapOf(savedHome.id to savedHome, gpsHome.id to gpsHome, work.id to work)
        val repo = SavedRouteRepository(dao, { id -> stations[id] ?: transit.station(id) })

        assertTrue(repo.save(savedHome.id, work.id))
        assertFalse(repo.save(gpsHome.id, work.id))
        assertEquals(1, repo.routes.first().size)
    }
}
