package nl.nanartravel.app.widget

import android.content.SharedPreferences
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.design.GlassThemeStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPreferencesTest {

    private class FakeSharedPreferences : SharedPreferences {
        val data = LinkedHashMap<String, Any?>()

        override fun getAll(): MutableMap<String, *> = HashMap(data)
        override fun getString(key: String, defValue: String?): String? = data[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? MutableSet<String>) ?: defValues
        override fun getInt(key: String, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = FakeEditor(data)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        private class FakeEditor(private val target: MutableMap<String, Any?>) : SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            private var clearAll = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor = apply { pending[key] = value }
            override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                pending[key] = values?.let { HashSet(it) }
            }
            override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply { pending[key] = value }
            override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply { pending[key] = value }
            override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply { pending[key] = value }
            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply { pending[key] = value }
            override fun remove(key: String): SharedPreferences.Editor = apply { pending[key] = null }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) target.clear()
                pending.forEach { (k, v) ->
                    if (v == null) target.remove(k) else target[k] = v
                }
            }
        }
    }

    @Test
    fun resolvedBackgroundAlphaStaysStrictlyBetween1And254WhenBlurEnabled() {
        for (percent in listOf(-10, 0, 1, 15, 35, 62, 80, 95, 100, 120)) {
            val alpha = resolvedBackgroundAlpha(useBlurGlass = true, opacityPercent = percent)
            assertTrue("Expected alpha >= 1 for $percent, was $alpha", alpha >= 1)
            assertTrue("Expected alpha <= 254 for $percent, was $alpha", alpha <= 254)
        }
        assertEquals(245, resolvedBackgroundAlpha(useBlurGlass = false, opacityPercent = 62))
        assertEquals(245, resolvedBackgroundAlpha(useBlurGlass = false, opacityPercent = 20))
    }

    @Test
    fun boardModeFilterMatchesExpectedTransitModes() {
        TransitMode.entries.forEach { mode ->
            assertTrue(BoardModeFilter.ALL.matches(mode))
        }
        assertTrue(BoardModeFilter.TRAIN_ONLY.matches(TransitMode.INTERCITY))
        assertTrue(BoardModeFilter.TRAIN_ONLY.matches(TransitMode.SPRINTER))
        assertFalse(BoardModeFilter.TRAIN_ONLY.matches(TransitMode.BUS))
        assertFalse(BoardModeFilter.TRAIN_ONLY.matches(TransitMode.TRAM))
        assertFalse(BoardModeFilter.TRAIN_ONLY.matches(TransitMode.METRO))
        assertFalse(BoardModeFilter.TRAIN_ONLY.matches(TransitMode.WALK))

        assertTrue(BoardModeFilter.LOCAL_TRANSIT.matches(TransitMode.BUS))
        assertTrue(BoardModeFilter.LOCAL_TRANSIT.matches(TransitMode.TRAM))
        assertTrue(BoardModeFilter.LOCAL_TRANSIT.matches(TransitMode.METRO))
        assertFalse(BoardModeFilter.LOCAL_TRANSIT.matches(TransitMode.INTERCITY))
        assertFalse(BoardModeFilter.LOCAL_TRANSIT.matches(TransitMode.SPRINTER))
    }

    @Test
    fun effectiveRouteLabelAndEndpointsSwapCleanlyWhenReversed() {
        val ut = Station("ut", "Utrecht Centraal", "Utrecht CS")
        val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven")
        val route = SavedRoute(id = 7L, from = ut, to = ehv, pinned = true, platformAlerts = false)

        assertEquals("Utrecht CS → Eindhoven", effectiveRouteLabel(route, reversed = false))
        assertEquals("Eindhoven → Utrecht CS", effectiveRouteLabel(route, reversed = true))
        assertEquals(ut to ehv, effectiveEndpoints(route, reversed = false))
        assertEquals(ehv to ut, effectiveEndpoints(route, reversed = true))
    }

    @Test
    fun tripAndBoardConfigsAreScopedPerAppWidgetIdAndCleanedUpOnRemove() {
        val prefs = WidgetPreferences(FakeSharedPreferences())

        prefs.saveTripConfig(
            appWidgetId = 101,
            config = TripWidgetConfig(
                savedRouteId = 42L,
                reversed = true,
                showLeaveAt = false,
                appearanceOverride = AppearanceMode.DARK_AMOLED,
                glassStyleOverride = GlassThemeStyle.COBALT,
                useBlurGlass = true,
                opacityPercent = 45,
            ),
        )
        prefs.saveTripConfig(
            appWidgetId = 102,
            config = TripWidgetConfig(
                savedRouteId = 99L,
                reversed = false,
                showLeaveAt = true,
                appearanceOverride = AppearanceMode.LIGHT,
                glassStyleOverride = GlassThemeStyle.PINE,
                useBlurGlass = false,
                opacityPercent = 90,
            ),
        )

        val c101 = prefs.tripConfig(101)
        val c102 = prefs.tripConfig(102)
        assertEquals(42L, c101.savedRouteId)
        assertTrue(c101.reversed)
        assertFalse(c101.showLeaveAt)
        assertEquals(AppearanceMode.DARK_AMOLED, c101.appearanceOverride)
        assertEquals(GlassThemeStyle.COBALT, c101.glassStyleOverride)
        assertTrue(c101.useBlurGlass)
        assertEquals(45, c101.opacityPercent)

        assertEquals(99L, c102.savedRouteId)
        assertFalse(c102.reversed)
        assertTrue(c102.showLeaveAt)
        assertEquals(GlassThemeStyle.PINE, c102.glassStyleOverride)
        assertFalse(c102.useBlurGlass)

        assertFalse(prefs.toggleTripReversed(101))
        assertFalse(prefs.tripConfig(101).reversed)
        assertFalse(prefs.tripConfig(102).reversed)

        prefs.saveBoardConfig(
            appWidgetId = 205,
            config = BoardWidgetConfig(
                stationJson = "{\"id\":\"ut\"}",
                modeFilter = BoardModeFilter.LOCAL_TRANSIT,
                glassStyleOverride = GlassThemeStyle.AMETHYST,
                opacityPercent = 70,
            ),
        )
        val b205 = prefs.boardConfig(205)
        assertEquals("{\"id\":\"ut\"}", b205.stationJson)
        assertEquals(BoardModeFilter.LOCAL_TRANSIT, b205.modeFilter)
        assertEquals(GlassThemeStyle.AMETHYST, b205.glassStyleOverride)
        assertEquals(70, b205.opacityPercent)

        prefs.remove(101)
        val cleared = prefs.tripConfig(101)
        assertNull(cleared.savedRouteId)
        assertFalse(cleared.reversed)
        assertTrue(cleared.showLeaveAt)
        assertNull(cleared.appearanceOverride)
        assertNull(cleared.glassStyleOverride)
        assertTrue(cleared.useBlurGlass)
        assertEquals(DEFAULT_OPACITY_PERCENT, cleared.opacityPercent)
        // Other widgets stay untouched
        assertEquals(99L, prefs.tripConfig(102).savedRouteId)
    }
}
