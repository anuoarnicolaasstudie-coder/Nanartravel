package nl.nanartravel.app.ui.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavScrubTest {

    @Test
    fun scrubTabIndexMapsSegmentsAndClamps() {
        val barWidth = 400f
        assertEquals(0, scrubTabIndex(-20f, barWidth, 4))
        assertEquals(0, scrubTabIndex(50f, barWidth, 4))
        assertEquals(1, scrubTabIndex(150f, barWidth, 4))
        assertEquals(2, scrubTabIndex(250f, barWidth, 4))
        assertEquals(3, scrubTabIndex(350f, barWidth, 4))
        assertEquals(3, scrubTabIndex(480f, barWidth, 4))
        assertEquals(0, scrubTabIndex(100f, 0f, 4))
    }

    @Test
    fun scrubTabIndexSupportsRtl() {
        val barWidth = 400f
        assertEquals(3, scrubTabIndex(20f, barWidth, 4, isRtl = true))
        assertEquals(0, scrubTabIndex(380f, barWidth, 4, isRtl = true))
    }

    @Test
    fun scrubLensPositionCentersOnTabsAndClamps() {
        val barWidth = 400f
        assertEquals(0f, scrubLensPosition(0f, barWidth, 4), 0.001f)
        assertEquals(0f, scrubLensPosition(50f, barWidth, 4), 0.001f)
        assertEquals(1f, scrubLensPosition(150f, barWidth, 4), 0.001f)
        assertEquals(2f, scrubLensPosition(250f, barWidth, 4), 0.001f)
        assertEquals(3f, scrubLensPosition(350f, barWidth, 4), 0.001f)
        assertEquals(3f, scrubLensPosition(450f, barWidth, 4), 0.001f)
        assertEquals(3f, scrubLensPosition(50f, barWidth, 4, isRtl = true), 0.001f)
    }

    @Test
    fun lensStretchIncreasesWithVelocityAndConservesArea() {
        val (restX, restY) = lensStretchForVelocity(0f)
        assertEquals(1f, restX, 0.001f)
        assertEquals(1f, restY, 0.001f)

        val (fastX, fastY) = lensStretchForVelocity(5f)
        assertTrue(fastX > 1.1f)
        assertTrue(fastY < 1f)
        assertEquals(1f, fastX * fastY * fastY, 0.01f)

        val (negX, negY) = lensStretchForVelocity(-5f)
        assertEquals(fastX, negX, 0.001f)
        assertEquals(fastY, negY, 0.001f)

        val (cappedX, _) = lensStretchForVelocity(99f)
        assertTrue(cappedX <= 1.43f)
    }
}
