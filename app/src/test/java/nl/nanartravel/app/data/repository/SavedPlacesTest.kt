package nl.nanartravel.app.data.repository

import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedPlacesTest {
    private class MemoryStore : PlaceStore {
        val values = mutableMapOf<String, String>()
        override fun read(key: String) = values[key]
        override fun write(key: String, value: String?) {
            if (value == null) values.remove(key) else values[key] = value
        }
    }

    private fun place(id: String) = Station(id, "Place $id", id, location = GeoPoint(52.0, 5.0), isAddress = true)

    @Test
    fun recentPlacesAreNewestFirstWithoutDoublesAndLimited() {
        val places = SavedPlaces(MemoryStore())
        listOf("a", "b", "c", "a", "d", "e", "f").forEach { places.remember(place(it)) }
        assertEquals(listOf("f", "e", "d", "a", "c"), places.recent.value.map { it.id })
    }

    @Test
    fun theGpsPositionIsNeverRemembered() {
        val places = SavedPlaces(MemoryStore())
        places.remember(Station(Station.CURRENT_LOCATION_ID, "GPS", "GPS", isCurrentLocation = true))
        places.setHome(Station(Station.CURRENT_LOCATION_ID, "GPS", "GPS", isCurrentLocation = true))
        assertEquals(emptyList<Station>(), places.recent.value)
        assertNull(places.home.value)
    }

    @Test
    fun everythingSurvivesARestart() {
        val store = MemoryStore()
        SavedPlaces(store).apply {
            setHome(place("home"))
            setWork(place("work"))
            remember(place("x"))
        }
        val reopened = SavedPlaces(store)
        assertEquals("Place home", reopened.home.value?.name)
        assertEquals("Place work", reopened.work.value?.name)
        assertEquals(listOf("x"), reopened.recent.value.map { it.id })
        assertEquals(true, reopened.home.value?.isAddress)
    }

    @Test
    fun savedPlaceModelAndGpsPlaceConversionPersistCleanly() {
        val store = MemoryStore()
        val gpsStation = Station(
            id = Station.CURRENT_LOCATION_ID,
            name = "Heisterberg 4G, Hoensbroek",
            shortName = "Heisterberg 4G",
            location = GeoPoint(50.923, 5.927),
            isCurrentLocation = true,
            isAddress = true,
        )
        val convertedHome = gpsStation.asSavedPlaceStation("HOME")
        SavedPlaces(store).apply {
            saveHomePlace(convertedHome.toSavedPlace())
            saveWorkPlace(SavedPlace(name = "Stationsstraat, Sittard", subtitle = "Sittard", latitude = 51.001, longitude = 5.858))
        }
        val reopened = SavedPlaces(store)
        assertEquals("Heisterberg 4G, Hoensbroek", reopened.home.value?.name)
        assertEquals(false, reopened.home.value?.isCurrentLocation)
        assertEquals("Stationsstraat, Sittard", reopened.work.value?.name)
        assertEquals(51.001, reopened.work.value?.location?.lat ?: 0.0, 1e-4)
    }

    @Test
    fun extraPlacesSupportMoreThanTwoPlacesAndPersist() {
        val store = MemoryStore()
        val places = SavedPlaces(store)
        val home = Station(id = "home-1", name = "Thuisstraat 1, Utrecht", shortName = "Thuis", location = GeoPoint(52.09, 5.12), isAddress = true)
        val work = Station(id = "work-1", name = "Werkplein 2, Utrecht", shortName = "Werk", location = GeoPoint(52.10, 5.13), isAddress = true)
        val school = Station(id = "school-1", name = "Fontys Eindhoven", shortName = "Fontys", location = GeoPoint(51.451, 5.481), isAddress = true)
        val gym = Station(id = "gym-1", name = "Sportlaan 10, Sittard", shortName = "Gym", location = GeoPoint(51.002, 5.869), isAddress = true)

        places.setHome(home)
        places.setWork(work)
        places.addExtraPlace(school)
        places.addExtraPlace(gym)
        assertEquals(2, places.extraPlaces.value.size)

        val updatedSchool = school.copy(name = "TU Eindhoven", shortName = "TU/e")
        places.updateExtraPlace(0, updatedSchool)

        val reopened = SavedPlaces(store)
        assertEquals(listOf("TU Eindhoven", "Sportlaan 10, Sittard"), reopened.extraPlaces.value.map { it.name })

        reopened.removeExtraPlace("gym-1")
        assertEquals(listOf("school-1"), SavedPlaces(store).extraPlaces.value.map { it.id })
    }

    @Test
    fun customNamesPersistAndFallbackToShortNameWhenBlank() {
        val store = MemoryStore()
        val places = SavedPlaces(store)
        val rondom = Station(
            id = "addr-rondom-1",
            name = "de Rondom 1, Eindhoven",
            shortName = "de Rondom 1",
            location = GeoPoint(51.448, 5.490),
            isAddress = true,
        )
        val gym = Station(
            id = "addr-gym-1",
            name = "Sportlaan 10, Sittard",
            shortName = "Sportlaan 10",
            location = GeoPoint(51.002, 5.869),
            isAddress = true,
        )

        places.addExtraPlace(rondom, customName = "  School  ")
        places.addExtraPlace(gym, customName = "   ")

        val reopened = SavedPlaces(store)
        assertEquals("School", reopened.displayNameFor(rondom))
        assertEquals("School", rondom.displayName(reopened.placeLabels.value))
        assertEquals("Sportlaan 10", reopened.displayNameFor(gym))
        assertNull(reopened.placeLabels.value[gym.id])
    }

    @Test
    fun renameUpdateAndRemoveKeepPlaceLabelsClean() {
        val store = MemoryStore()
        val places = SavedPlaces(store)
        val rondom = Station("addr-1", "de Rondom 1, Eindhoven", "de Rondom 1", location = GeoPoint(51.448, 5.490), isAddress = true)
        val campus = Station("addr-2", "Rachelsmolen 1, Eindhoven", "Rachelsmolen 1", location = GeoPoint(51.451, 5.481), isAddress = true)

        places.addExtraPlace(rondom, customName = "School")
        places.renamePlace(rondom.id, "Fontys")
        assertEquals("Fontys", SavedPlaces(store).displayNameFor(rondom))

        // Renaming to blank removes the custom label and falls back to shortName.
        places.renamePlace(rondom.id, "  ")
        assertEquals("de Rondom 1", SavedPlaces(store).displayNameFor(rondom))

        // Replacing the place moves the custom name to the new station and drops the old key.
        places.renamePlace(rondom.id, "School")
        places.updateExtraPlace(0, campus, customName = "Campus")
        val afterUpdate = SavedPlaces(store)
        assertNull(afterUpdate.placeLabels.value[rondom.id])
        assertEquals("Campus", afterUpdate.displayNameFor(campus))

        // Removing the place cleans up its stored custom label.
        afterUpdate.removeExtraPlace(campus.id)
        assertEquals(emptyMap<String, String>(), SavedPlaces(store).placeLabels.value)
    }

    @Test
    fun legacyStoredJsonWithoutLabelsLoadsCleanlyAndIgnoresCorruptLabels() {
        val store = MemoryStore()
        val legacyPlace = Station("legacy-1", "de Rondom 1, Eindhoven", "de Rondom 1", location = GeoPoint(51.448, 5.490), isAddress = true)
        // Simulate legacy storage written before place_labels existed.
        store.values["extra"] = nl.nanartravel.app.data.local.JourneyCodec.encodeStation(legacyPlace)

        val reopened = SavedPlaces(store)
        assertEquals(listOf("legacy-1"), reopened.extraPlaces.value.map { it.id })
        assertEquals(emptyMap<String, String>(), reopened.placeLabels.value)
        assertEquals("de Rondom 1", reopened.displayNameFor(legacyPlace))

        // Corrupt labels JSON falls back safely to empty map without losing saved places.
        store.values["place_labels"] = "{not valid json"
        val recovered = SavedPlaces(store)
        assertEquals(listOf("legacy-1"), recovered.extraPlaces.value.map { it.id })
        assertEquals(emptyMap<String, String>(), recovered.placeLabels.value)
    }

    @Test
    fun resavingExistingPlaceWithoutCustomNamePreservesLabelAndLegacyStationJsonDecodes() {
        val store = MemoryStore()
        val places = SavedPlaces(store)
        val home = Station("saved_place_home", "Stationsstraat 107, Sittard", "Stationsstraat 107", location = GeoPoint(51.0, 5.86), isAddress = true)
        places.setHome(home, customName = "Thuis Sittard")
        // Updating the place slot without a new customName must not erase the saved custom label.
        places.setHome(home, customName = null)

        val reopened = SavedPlaces(store)
        assertEquals("Thuis Sittard", reopened.displayNameFor(home))

        // Legacy StoredStation JSON missing optional/newer fields still decodes cleanly.
        val legacyJson = """{"id":"legacy-station","name":"Stationsstraat 107, Sittard","shortName":"Stationsstraat 107"}"""
        val decoded = nl.nanartravel.app.data.local.JourneyCodec.decodeStation(legacyJson)
        assertEquals("Stationsstraat 107, Sittard", decoded?.name)
        assertEquals("Stationsstraat 107", decoded?.shortName)
    }
}
