package nl.nanartravel.app.ui.journey

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyMotionTest {

    @Test
    fun refreshFinishTargetCompletesCurrentRevolutionWithoutSnappingBack() {
        assertEquals(0f, refreshFinishTargetDegrees(0f), 0.001f)
        assertEquals(0f, refreshFinishTargetDegrees(0.4f), 0.001f)
        assertEquals(360f, refreshFinishTargetDegrees(12f), 0.001f)
        assertEquals(360f, refreshFinishTargetDegrees(217f), 0.001f)
        assertEquals(360f, refreshFinishTargetDegrees(359.5f), 0.001f)
        assertEquals(720f, refreshFinishTargetDegrees(410f), 0.001f)
        assertEquals(0f, refreshFinishTargetDegrees(Float.NaN), 0.001f)
    }

    @Test
    fun refreshFinishDurationScalesMonotonicallyWithRemainingArc() {
        val short = refreshFinishDurationMs(30f)
        val medium = refreshFinishDurationMs(180f)
        val full = refreshFinishDurationMs(360f)
        assertTrue(short in 160..600)
        assertTrue(medium in 160..600)
        assertTrue(full in 160..600)
        assertTrue(short < medium && medium < full)
    }

    @Test
    fun bellRingOscillationAlternatesAndDecaysToZero() {
        val peaks = BellRingOscillationDegrees
        assertTrue(peaks.size >= 4)
        assertEquals(0f, peaks.last(), 0.001f)
        for (i in 0 until peaks.lastIndex - 1) {
            assertTrue("Amplitude must decay at index $i", abs(peaks[i]) > abs(peaks[i + 1]))
            assertTrue("Direction must alternate at index $i", peaks[i] * peaks[i + 1] < 0f)
        }
    }

    @Test
    fun planStripCenterOffsetCentersChipAndGuardsInvalidBounds() {
        assertEquals(-400, planStripCenterOffsetPx(viewportWidthPx = 1000, chipWidthPx = 200))
        assertEquals(0, planStripCenterOffsetPx(viewportWidthPx = 0, chipWidthPx = 200))
        assertEquals(0, planStripCenterOffsetPx(viewportWidthPx = 200, chipWidthPx = 250))
        assertEquals(0, planStripCenterOffsetPx(viewportWidthPx = 1000, chipWidthPx = 0))
    }

    @Test
    fun staggeredStopProgressUnveilsSequentiallyAndCompletesAtOne() {
        assertEquals(0f, staggeredStopProgress(0f, index = 0, totalCount = 5), 0.001f)
        assertEquals(1f, staggeredStopProgress(1f, index = 4, totalCount = 5), 0.001f)
        val firstMid = staggeredStopProgress(0.35f, index = 0, totalCount = 6)
        val lastMid = staggeredStopProgress(0.35f, index = 5, totalCount = 6)
        assertTrue("Earlier stop ($firstMid) leads later stop ($lastMid)", firstMid > lastMid)
        assertEquals(1f, staggeredStopProgress(1f, index = 11, totalCount = 12), 0.001f)
    }

    @Test
    fun planChipEmphasisTracksHorizontalPagerSwipeSmoothly() {
        assertEquals(1f, planChipEmphasis(index = 2, currentPage = 2, pageOffsetFraction = 0f), 0.001f)
        assertEquals(0f, planChipEmphasis(index = 0, currentPage = 2, pageOffsetFraction = 0f), 0.001f)
        assertEquals(0.6f, planChipEmphasis(index = 2, currentPage = 2, pageOffsetFraction = 0.4f), 0.001f)
        assertEquals(0.4f, planChipEmphasis(index = 3, currentPage = 2, pageOffsetFraction = 0.4f), 0.001f)
    }
}
