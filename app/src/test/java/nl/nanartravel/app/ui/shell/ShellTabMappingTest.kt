package nl.nanartravel.app.ui.shell

import nl.nanartravel.app.ui.components.AppTab
import nl.nanartravel.app.ui.kit.LiquidTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellTabMappingTest {
    @Test
    fun appTabAndLiquidTabRoundTrip() {
        assertEquals(AppTab.entries.size, LiquidTab.entries.size)
        for (appTab in AppTab.entries) {
            val liquidTab = appTab.toLiquidTab()
            assertEquals(appTab.name, liquidTab.name)
            assertEquals(appTab, liquidTab.toAppTab())
        }
    }

    @Test
    fun shellBackStateActiveThreshold() {
        val state = ShellBackState()
        assertFalse(state.active)
        state.progress = 0.25f
        assertTrue(state.active)
        state.progress = 0f
        assertFalse(state.active)
    }
}
