package nl.nanartravel.app.ui.design

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerStateTest {

    @Test
    fun effectiveLowPowerFollowsBothOsBatterySaverAndManualToggle() {
        val state = NanarPowerState(isOsBatterySaverInitial = false, isManualLowPowerInitial = false)
        assertFalse(state.isLowPowerEffective)

        state.isOsBatterySaver = true
        assertTrue(state.isLowPowerEffective)

        state.isOsBatterySaver = false
        assertFalse(state.isLowPowerEffective)

        state.isManualLowPowerMode = true
        assertTrue(state.isLowPowerEffective)

        state.isOsBatterySaver = true
        state.isManualLowPowerMode = false
        assertTrue(state.isLowPowerEffective)

        state.isOsBatterySaver = false
        assertFalse(state.isLowPowerEffective)
    }
}
