package nl.nanartravel.app.ui.motion

import nl.nanartravel.app.ui.motion.SheetMotion.Companion.closesOnRelease
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetMotionTest {
    private val height = 2000f

    @Test
    fun `a small drag let go slowly settles back`() {
        assertFalse(closesOnRelease(at = 300f, height = height, velocity = 0f))
    }

    @Test
    fun `a quick flick down closes even after a short drag`() {
        assertTrue(closesOnRelease(at = 120f, height = height, velocity = 3000f))
    }

    @Test
    fun `pulled past a third and let go closes`() {
        assertTrue(closesOnRelease(at = 700f, height = height, velocity = 0f))
    }

    @Test
    fun `pulled far but flung back up stays open`() {
        assertFalse(closesOnRelease(at = 900f, height = height, velocity = -2500f))
    }

    @Test
    fun `pulled above its resting place never closes`() {
        assertFalse(closesOnRelease(at = -40f, height = height, velocity = 0f))
    }
}
