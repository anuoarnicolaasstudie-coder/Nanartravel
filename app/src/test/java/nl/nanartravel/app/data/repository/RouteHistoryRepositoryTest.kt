package nl.nanartravel.app.data.repository

import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.history
import nl.nanartravel.app.ui.i18n.retentionLabel
import nl.nanartravel.app.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteHistoryRepositoryTest {
    private class MemoryHistoryStore : RouteHistoryStore {
        val values = mutableMapOf<String, String>()
        override fun read(key: String): String? = values[key]
        override fun write(key: String, value: String?) {
            if (value == null) values.remove(key) else values[key] = value
        }
    }

    private val dayMs = RouteHistoryRepository.DAY_MS
    private val baseTimeMs = 1_760_000_000_000L

    private fun station(id: String, name: String = "Station $id", shortName: String = name) = Station(
        id = id,
        name = name,
        shortName = shortName,
        location = GeoPoint(52.09, 5.11),
    )

    private fun savedRoute(from: Station, to: Station, id: Long = 1L) = SavedRoute(
        id = id,
        from = from,
        to = to,
        pinned = true,
        platformAlerts = false,
    )

    @Test
    fun enforcesFiftyRouteHardCapWithoutSilentEvictionAndAllowsExistingUpdates() {
        var now = baseTimeMs
        val repo = RouteHistoryRepository(MemoryHistoryStore(), clock = { now })
        val origin = station("ut", "Utrecht Centraal", "Utrecht C.")

        val recordedKeys = mutableListOf<String>()
        for (i in 1..RouteHistoryRepository.MAX_HISTORY_ROUTES) {
            val dest = station("s$i", "Station $i")
            val result = repo.recordRoute(origin, dest, now + i * 1_000L)
            assertEquals(RecordRouteResult.RECORDED, result)
            recordedKeys += RouteHistoryRepository.routeKey(origin, dest)
        }
        assertEquals(50, repo.state.value.count)
        assertTrue(repo.state.value.isFull)

        // 51st distinct route is rejected without evicting any existing route.
        val dest51 = station("s51", "Station 51")
        val fullResult = repo.recordRoute(origin, dest51, now + 60_000L)
        assertEquals(RecordRouteResult.FULL, fullResult)
        assertEquals(50, repo.state.value.count)
        assertTrue(repo.state.value.isFull)
        assertEquals(recordedKeys.toSet(), repo.state.value.entries.map { it.key }.toSet())
        assertFalse(repo.state.value.entries.any { it.to.id == "s51" })

        // Recording an already-tracked route while full increments its count and moves it to top.
        val firstDest = station("s1", "Station 1")
        val updateResult = repo.recordRoute(origin, firstDest, now + 70_000L)
        assertEquals(RecordRouteResult.UPDATED, updateResult)
        assertEquals(50, repo.state.value.count)
        assertEquals("s1", repo.state.value.entries.first().to.id)
        assertEquals(2, repo.state.value.entries.first().count)

        // Deleting one route frees a slot so the 51st route can now be recorded.
        repo.deleteEntry(RouteHistoryRepository.routeKey(origin, station("s2")))
        assertEquals(49, repo.state.value.count)
        assertFalse(repo.state.value.isFull)
        assertEquals(RecordRouteResult.RECORDED, repo.recordRoute(origin, dest51, now + 80_000L))
        assertEquals(50, repo.state.value.count)
        assertTrue(repo.state.value.isFull)
        assertTrue(repo.state.value.entries.any { it.to.id == "s51" })
    }

    @Test
    fun prunesExpiredEntriesForOneMonthAndTwoWeekRetentions() {
        var now = baseTimeMs
        val repo = RouteHistoryRepository(MemoryHistoryStore(), clock = { now })
        val ut = station("ut")
        val rOld = station("old")
        val rBorder = station("border")
        val rFresh = station("fresh")

        assertEquals(RouteHistoryRetention.ONE_MONTH, repo.state.value.retention)
        repo.recordRoute(ut, rOld, now)
        repo.recordRoute(ut, rBorder, now + dayMs)
        repo.recordRoute(ut, rFresh, now + 20 * dayMs)

        // At day 30: rOld (30d old) expires; rBorder (29d old) and rFresh (10d old) stay.
        now = baseTimeMs + 30 * dayMs
        val removed = repo.pruneExpired(now)
        assertEquals(1, removed)
        assertEquals(listOf("fresh", "border"), repo.state.value.entries.map { it.to.id })

        // Switch to 2 weeks: rBorder (29d old) is pruned immediately; rFresh (10d old) stays.
        repo.setRetention(RouteHistoryRetention.TWO_WEEKS, now)
        assertEquals(RouteHistoryRetention.TWO_WEEKS, repo.state.value.retention)
        assertEquals(listOf("fresh"), repo.state.value.entries.map { it.to.id })

        // At day 34 (14 days after rFresh at day 20): rFresh expires too.
        now = baseTimeMs + 34 * dayMs
        assertEquals(1, repo.pruneExpired(now))
        assertTrue(repo.state.value.entries.isEmpty())
        assertNull(repo.state.value.nextAutoDeleteEpochMs)
    }

    @Test
    fun switchingOneMonthToTwoWeeksImmediatelyPrunesFifteenToTwentyNineDayEntries() {
        val store = MemoryHistoryStore()
        val now = baseTimeMs + 30 * dayMs
        val repo = RouteHistoryRepository(store, clock = { now })
        val ut = station("ut")

        repo.recordRoute(ut, station("d5"), now - 5 * dayMs)
        repo.recordRoute(ut, station("d15"), now - 15 * dayMs)
        repo.recordRoute(ut, station("d22"), now - 22 * dayMs)
        repo.recordRoute(ut, station("d29"), now - 29 * dayMs)
        assertEquals(4, repo.state.value.count)

        repo.setRetention(RouteHistoryRetention.TWO_WEEKS, now)
        assertEquals(listOf("d5"), repo.state.value.entries.map { it.to.id })

        // Persists across restart.
        val reopened = RouteHistoryRepository(store, clock = { now })
        assertEquals(RouteHistoryRetention.TWO_WEEKS, reopened.state.value.retention)
        assertEquals(listOf("d5"), reopened.state.value.entries.map { it.to.id })
    }

    @Test
    fun autoExpiryFreesSlotWhenHistoryWasFull() {
        var now = baseTimeMs
        val repo = RouteHistoryRepository(MemoryHistoryStore(), clock = { now })
        val ut = station("ut")

        repo.recordRoute(ut, station("s1"), now)
        for (i in 2..RouteHistoryRepository.MAX_HISTORY_ROUTES) {
            repo.recordRoute(ut, station("s$i"), now + 5 * dayMs + i * 1_000L)
        }
        assertTrue(repo.state.value.isFull)

        // Advance 30 days so only s1 expires; recording s51 prunes s1 first and succeeds.
        now = baseTimeMs + 30 * dayMs
        assertEquals(RecordRouteResult.RECORDED, repo.recordRoute(ut, station("s51"), now))
        assertEquals(50, repo.state.value.count)
        assertFalse(repo.state.value.entries.any { it.to.id == "s1" })
        assertTrue(repo.state.value.entries.any { it.to.id == "s51" })
    }

    @Test
    fun recommendsFrequentRouteAtThresholdSkipsSavedAndRespectsDismissal() {
        val store = MemoryHistoryStore()
        var now = baseTimeMs
        val repo = RouteHistoryRepository(store, clock = { now })
        val ut = station("ut", "Utrecht Centraal", "Utrecht C.")
        val ehv = station("ehv", "Eindhoven Centraal", "Eindhoven C.")
        val ams = station("ams", "Amsterdam Centraal", "Amsterdam C.")

        // 1 and 2 trips do not trigger recommendation.
        repo.recordRoute(ut, ehv, now)
        repo.recordRoute(ut, ehv, now + 1_000L)
        assertNull(repo.recommendRoute(emptyList(), now + 2_000L))

        // 3rd trip triggers recommendation.
        repo.recordRoute(ut, ehv, now + 3_000L)
        val firstRec = repo.recommendRoute(emptyList(), now + 4_000L)
        assertNotNull(firstRec)
        assertEquals(RouteHistoryRepository.routeKey(ut, ehv), firstRec!!.key)
        assertEquals(3, firstRec.count)

        // Second frequent route with higher count wins.
        repeat(4) { i -> repo.recordRoute(ut, ams, now + 10_000L + i * 1_000L) }
        val topRec = repo.recommendRoute(emptyList(), now + 20_000L)
        assertEquals(RouteHistoryRepository.routeKey(ut, ams), topRec!!.key)
        assertEquals(4, topRec.count)

        // Already in SavedRouteRepository -> skipped, falls back to ut -> ehv.
        val saved = listOf(savedRoute(ut, ams, id = 1L))
        val fallbackRec = repo.recommendRoute(saved, now + 20_000L)
        assertEquals(RouteHistoryRepository.routeKey(ut, ehv), fallbackRec!!.key)

        // Dismissing ut -> ehv persists across restart and returns null when none eligible.
        repo.dismissRecommendation(fallbackRec.key)
        assertNull(repo.recommendRoute(saved, now + 20_000L))
        val reopened = RouteHistoryRepository(store, clock = { now + 20_000L })
        assertNull(reopened.recommendRoute(saved, now + 20_000L))
        assertTrue(fallbackRec.key in reopened.state.value.dismissedRecommendationKeys)
    }

    @Test
    fun ignoresInvalidOrUnresolvedGpsAndNormalizesResolvedGpsToStableKey() {
        val repo = RouteHistoryRepository(MemoryHistoryStore(), clock = { baseTimeMs })
        val ehv = station("ehv", "Eindhoven Centraal", "Eindhoven C.")

        assertEquals(RecordRouteResult.IGNORED, repo.recordRoute(Station.Empty, ehv, baseTimeMs))
        assertEquals(RecordRouteResult.IGNORED, repo.recordRoute(ehv, Station.Empty, baseTimeMs))
        assertEquals(RecordRouteResult.IGNORED, repo.recordRoute(ehv, ehv, baseTimeMs))

        val unresolvedGps = Station(Station.CURRENT_LOCATION_ID, "Huidige locatie", "Huidige locatie", isCurrentLocation = true)
        val unlabeledGps = unresolvedGps.copy(location = GeoPoint(52.0891, 5.1102))
        assertEquals(RecordRouteResult.IGNORED, repo.recordRoute(unresolvedGps, ehv, baseTimeMs))
        assertEquals(RecordRouteResult.IGNORED, repo.recordRoute(unlabeledGps, ehv, baseTimeMs))
        assertEquals(0, repo.state.value.count)

        val resolvedNl = Station(
            id = Station.CURRENT_LOCATION_ID,
            name = "Huidige locatie • Stationshal, Utrecht",
            shortName = "Stationshal, Utrecht",
            location = GeoPoint(52.0891, 5.1102),
            isCurrentLocation = true,
        )
        val resolvedEnNearby = Station(
            id = Station.CURRENT_LOCATION_ID,
            name = "Current location • Stationshal, Utrecht",
            shortName = "Stationshal, Utrecht",
            location = GeoPoint(52.0892, 5.1101),
            isCurrentLocation = true,
        )
        assertEquals(RecordRouteResult.RECORDED, repo.recordRoute(resolvedNl, ehv, baseTimeMs))
        assertEquals(RecordRouteResult.UPDATED, repo.recordRoute(resolvedEnNearby, ehv, baseTimeMs + 5_000L))
        assertEquals(1, repo.state.value.count)
        val entry = repo.state.value.entries.single()
        assertEquals(2, entry.count)
        assertFalse(entry.from.isCurrentLocation)
        assertTrue(entry.from.isAddress)
        assertEquals("Stationshal, Utrecht", entry.from.name)
    }

    @Test
    fun survivesJsonStoreRoundTripClearAllAndCorruptStorageFallback() {
        val store = MemoryHistoryStore()
        val now = baseTimeMs
        val from = Station(
            id = "addr-home",
            name = "de Rondom 1, Eindhoven",
            shortName = "de Rondom 1",
            location = GeoPoint(51.448, 5.490),
            isAddress = true,
        )
        val to = Station(
            id = "ut",
            name = "Utrecht Centraal",
            shortName = "Utrecht C.",
            location = GeoPoint(52.089, 5.110),
            nsCode = "UT",
        )

        val repo = RouteHistoryRepository(store, clock = { now })
        repo.setRetention(RouteHistoryRetention.TWO_WEEKS, now)
        repeat(3) { i -> repo.recordRoute(from, to, now + i * 60_000L) }
        val key = RouteHistoryRepository.routeKey(from, to)
        repo.dismissRecommendation(key)

        val reopened = RouteHistoryRepository(store, clock = { now + 5 * 60_000L })
        assertEquals(RouteHistoryRetention.TWO_WEEKS, reopened.state.value.retention)
        assertEquals(1, reopened.state.value.count)
        val restored = reopened.state.value.entries.single()
        assertEquals(3, restored.count)
        assertEquals(from.name, restored.from.name)
        assertTrue(restored.from.isAddress)
        assertEquals("UT", restored.to.nsCode)
        assertEquals(now, restored.firstUsedEpochMs)
        assertEquals(now + 120_000L, restored.lastUsedEpochMs)
        assertEquals(now + 120_000L + 14 * dayMs, reopened.state.value.nextAutoDeleteEpochMs)
        assertTrue(key in reopened.state.value.dismissedRecommendationKeys)

        reopened.clearAll()
        assertTrue(reopened.state.value.entries.isEmpty())
        assertTrue(reopened.state.value.dismissedRecommendationKeys.isEmpty())
        assertFalse(reopened.state.value.isFull)
        assertNull(reopened.state.value.nextAutoDeleteEpochMs)
        assertEquals(RouteHistoryRetention.TWO_WEEKS, reopened.state.value.retention)

        // Corrupt JSON recovers cleanly to empty state and default retention.
        store.values["entries_json"] = "{broken"
        store.values["dismissed_recommendations"] = "not-json"
        store.values["retention"] = "UNKNOWN"
        val recovered = RouteHistoryRepository(store, clock = { now })
        assertTrue(recovered.state.value.entries.isEmpty())
        assertTrue(recovered.state.value.dismissedRecommendationKeys.isEmpty())
        assertEquals(RouteHistoryRetention.ONE_MONTH, recovered.state.value.retention)
    }

    @Test
    fun historyStringsProvideDistinctDutchAndEnglishCopy() {
        val nl = stringsFor(AppLanguage.NL).history
        val en = stringsFor(AppLanguage.EN).history

        assertEquals("2 weken", nl.retentionLabel(RouteHistoryRetention.TWO_WEEKS))
        assertEquals("1 maand", nl.retentionLabel(RouteHistoryRetention.ONE_MONTH))
        assertEquals("2 weeks", en.retentionLabel(RouteHistoryRetention.TWO_WEEKS))
        assertEquals("1 month", en.retentionLabel(RouteHistoryRetention.ONE_MONTH))
        assertTrue(nl.sectionTitle.isNotBlank() && en.sectionTitle.isNotBlank())
        assertTrue(nl.sectionTitle != en.sectionTitle)
        assertTrue(nl.fullMessage("2 weken").contains("2 weken"))
        assertTrue(en.fullMessage("1 month").contains("1 month"))
        assertTrue(nl.recommendationPrompt("Utrecht", "Eindhoven", 4).contains("4"))
        assertTrue(en.recommendationPrompt("Utrecht", "Eindhoven", 4).contains("4"))
    }
}
