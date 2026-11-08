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
}
