package nl.nanartravel.app.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvelopeHapticsTest {
    @Test
    fun `hold swell ramps smoothly and terminates at zero intensity`() {
        val spec = EnvelopeHaptics.holdSwellPoints()
        assertTrue(spec.points.size >= 2)
        assertEquals(0f, spec.points.last().intensity, 0.0001f)
        assertTrue(spec.points.first().intensity < spec.points[1].intensity)
    }

    @Test
    fun `rubber band sharpness and peak increase with stretch and end at zero`() {
        val low = EnvelopeHaptics.rubberBandPoints(0f)
        val high = EnvelopeHaptics.rubberBandPoints(1f)
        val clamped = EnvelopeHaptics.rubberBandPoints(2.5f)
        assertEquals(0f, low.points.last().intensity, 0.0001f)
        assertEquals(0f, high.points.last().intensity, 0.0001f)
        assertTrue(high.points.first().sharpness > low.points.first().sharpness)
        assertTrue(high.points.first().intensity > low.points.first().intensity)
        assertEquals(high, clamped)
    }

    @Test
    fun `commit double pulse has two peaks with zero valley and zero end`() {
        val spec = EnvelopeHaptics.commitDoublePulsePoints()
        assertEquals(4, spec.points.size)
        assertTrue(spec.points[0].intensity > 0f)
        assertEquals(0f, spec.points[1].intensity, 0.0001f)
        assertTrue(spec.points[2].intensity > spec.points[0].intensity)
        assertEquals(0f, spec.points[3].intensity, 0.0001f)
    }

    @Test
    fun `clampSpec enforces hardware bounds max size and zero end`() {
        val raw = EnvelopeSpec(
            initialSharpness = 1.5f,
            points = listOf(
                EnvelopePoint(1.2f, -0.2f, 2L),
                EnvelopePoint(0.7f, 0.8f, 5000L),
                EnvelopePoint(0.4f, 0.4f, 50L),
            ),
        )
        val clamped = EnvelopeHaptics.clampSpec(raw, minDurationMs = 15L, maxDurationMs = 500L, maxPoints = 2)
        assertEquals(1f, clamped.initialSharpness, 0.0001f)
        assertEquals(2, clamped.points.size)
        assertEquals(1f, clamped.points[0].intensity, 0.0001f)
        assertEquals(0f, clamped.points[0].sharpness, 0.0001f)
        assertEquals(15L, clamped.points[0].durationMs)
        assertEquals(0f, clamped.points[1].intensity, 0.0001f)
        assertEquals(500L, clamped.points[1].durationMs)
    }
}
