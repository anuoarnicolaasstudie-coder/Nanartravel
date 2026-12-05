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
    fun lensRectAtRestMatchesSegmentAndHonorsInset() {
        val rest = lensRectFor(position = 1f, velocityTabsPerSec = 0f, segWidthPx = 100f, heightPx = 52f, tabCount = 4, insetPx = 5f)
        assertEquals(105f, rest.left, 0.001f)
        assertEquals(205f, rest.right, 0.001f)
        assertEquals(5f, rest.top, 0.001f)
        assertEquals(57f, rest.bottom, 0.001f)
        assertEquals(100f, rest.width, 0.001f)
        assertEquals(52f, rest.height, 0.001f)
    }

    @Test
    fun lensRectGrowsLeadingSideWithTrailingEdgeLagAnd35PercentCap() {
        val right = lensRectFor(position = 1f, velocityTabsPerSec = 4f, segWidthPx = 100f, heightPx = 52f, tabCount = 4)
        assertEquals(100f, right.left, 0.001f)
        assertTrue(right.width > 100f && right.width < 135f)

        val left = lensRectFor(position = 2f, velocityTabsPerSec = -4f, segWidthPx = 100f, heightPx = 52f, tabCount = 4)
        assertEquals(300f, left.right, 0.001f)
        assertEquals(right.width, left.width, 0.001f)

        val cappedPos = lensRectFor(position = 1f, velocityTabsPerSec = 99f, segWidthPx = 100f, heightPx = 52f, tabCount = 4)
        assertEquals(135f, cappedPos.width, 0.001f)

        val cappedNeg = lensRectFor(position = 2f, velocityTabsPerSec = -99f, segWidthPx = 100f, heightPx = 52f, tabCount = 4)
        assertEquals(135f, cappedNeg.width, 0.001f)
    }

    @Test
    fun lensRectClampsBothEndsAndSupportsRtlSymmetry() {
        val leftClamp = lensRectFor(position = 0f, velocityTabsPerSec = -10f, segWidthPx = 100f, heightPx = 52f, tabCount = 4, insetPx = 5f)
        assertEquals(5f, leftClamp.left, 0.001f)
        assertEquals(105f, leftClamp.right, 0.001f)

        val rightClamp = lensRectFor(position = 3f, velocityTabsPerSec = 10f, segWidthPx = 100f, heightPx = 52f, tabCount = 4, insetPx = 5f)
        assertEquals(305f, rightClamp.left, 0.001f)
        assertEquals(405f, rightClamp.right, 0.001f)

        val overClamp = lensRectFor(position = 9f, velocityTabsPerSec = 10f, segWidthPx = 100f, heightPx = 52f, tabCount = 4, insetPx = 5f)
        assertTrue(overClamp.left >= 5f && overClamp.right <= 405f)

        val rtlRest = lensRectFor(position = 0f, velocityTabsPerSec = 0f, segWidthPx = 100f, heightPx = 52f, tabCount = 4, isRtl = true)
        assertEquals(300f, rtlRest.left, 0.001f)
        assertEquals(400f, rtlRest.right, 0.001f)

        val ltrFwd = lensRectFor(position = 1f, velocityTabsPerSec = 4f, segWidthPx = 100f, heightPx = 52f, tabCount = 4, isRtl = false)
        val rtlFwd = lensRectFor(position = 1f, velocityTabsPerSec = 4f, segWidthPx = 100f, heightPx = 52f, tabCount = 4, isRtl = true)
        assertEquals(400f - ltrFwd.right, rtlFwd.left, 0.001f)
        assertEquals(400f - ltrFwd.left, rtlFwd.right, 0.001f)

        val rtlRev = lensRectFor(position = 2f, velocityTabsPerSec = -4f, segWidthPx = 100f, heightPx = 52f, tabCount = 4, isRtl = true)
        assertEquals(100f, rtlRev.left, 0.001f)
        assertEquals(rtlFwd.width, rtlRev.width, 0.001f)
    }

    @Test
    fun lensSpecComputesExactSegmentBoundsAcrossResolutionChanges() {
        val inset = 15f
        val spec = nl.nanartravel.app.ui.liquid.LiquidLensSpec(
            rect = { barSize ->
                val innerW = (barSize.width - 2f * inset).coerceAtLeast(0f)
                val innerH = (barSize.height - 2f * inset).coerceAtLeast(0f)
                lensRectFor(1f, 0f, innerW / 4f, innerH, tabCount = 4, insetPx = inset)
            },
            lift = 0.12f,
        )
        val wqhd = spec.rect(androidx.compose.ui.geometry.Size(1430f, 248f))
        assertEquals(inset + (1430f - 30f) / 4f, wqhd.left, 0.01f)
        assertEquals((1430f - 30f) / 4f, wqhd.width, 0.01f)

        val fhd = spec.rect(androidx.compose.ui.geometry.Size(1030f, 186f))
        assertEquals(inset + (1030f - 30f) / 4f, fhd.left, 0.01f)
        assertEquals((1030f - 30f) / 4f, fhd.width, 0.01f)
    }
}
