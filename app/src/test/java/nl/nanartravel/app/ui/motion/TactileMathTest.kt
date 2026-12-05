package nl.nanartravel.app.ui.motion

import androidx.compose.ui.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private object TestUpstreamElement : Modifier.Element
private object TestFallbackElement : Modifier.Element
private object TestActiveElement : Modifier.Element

class TactileMathTest {
    @Test
    fun `combineTactileModifier preserves upstream modifier chain in low power and lively modes`() {
        val lowPowerResult = TestUpstreamElement.combineTactileModifier(
            lively = false,
            base = TestFallbackElement,
            active = { then(TestActiveElement) },
        )
        val lowPowerElements = lowPowerResult.foldIn(mutableListOf<Modifier.Element>()) { acc, element ->
            acc += element
            acc
        }
        assertEquals(listOf(TestUpstreamElement, TestFallbackElement), lowPowerElements)

        val livelyResult = TestUpstreamElement.combineTactileModifier(
            lively = true,
            base = TestFallbackElement,
            active = { then(TestActiveElement) },
        )
        val livelyElements = livelyResult.foldIn(mutableListOf<Modifier.Element>()) { acc, element ->
            acc += element
            acc
        }
        assertEquals(listOf(TestUpstreamElement, TestActiveElement), livelyElements)
    }

    @Test
    fun `jelly returns identity when inactive or invalid size`() {
        assertEquals(TactileMath.ZeroJelly, TactileMath.computeJelly(10f, 10f, 100f, 50f, 15f, 1f, 0f))
        assertEquals(TactileMath.ZeroJelly, TactileMath.computeJelly(10f, 10f, 0f, 50f, 15f, 1f, 1f))
        assertEquals(TactileMath.ZeroJelly, TactileMath.computeJelly(Float.NaN, 10f, 100f, 50f, 15f, 1f, 1f))
    }

    @Test
    fun `jelly clamps translation to reach and stretches along pull axis`() {
        val t = TactileMath.computeJelly(
            dx = 500f,
            dy = 0f,
            width = 200f,
            height = 100f,
            reachPx = 12f,
            amount = 1f,
            lean = 1f,
        )
        assertEquals(12f, t.translationX, 0.001f)
        assertEquals(0f, t.translationY, 0.001f)
        assertTrue(t.scaleX > 1f)
        assertTrue(t.scaleY < 1f)
    }

    @Test
    fun `card jelly scales proportionally below control jelly`() {
        val control = TactileMath.computeJelly(20f, 10f, 200f, 100f, 15f, TactileSize.Control.jelly, 1f)
        val card = TactileMath.computeJelly(20f, 10f, 200f, 100f, 15f, TactileSize.Card.jelly, 1f)
        assertTrue(card.translationX < control.translationX)
        assertTrue(card.translationY < control.translationY)
    }

    @Test
    fun `tilt is zero at center and bounded by degrees at corners`() {
        val center = TactileMath.computeTilt(100f, 50f, 200f, 100f, 3f, 1f)
        assertEquals(0f, center.rotationX, 0.001f)
        assertEquals(0f, center.rotationY, 0.001f)

        val topLeft = TactileMath.computeTilt(0f, 0f, 200f, 100f, 3f, 1f)
        assertEquals(-3f, topLeft.rotationX, 0.001f)
        assertEquals(3f, topLeft.rotationY, 0.001f)

        val clamped = TactileMath.computeTilt(400f, 200f, 200f, 100f, 3f, 1f)
        assertEquals(3f, clamped.rotationX, 0.001f)
        assertEquals(-3f, clamped.rotationY, 0.001f)
    }

    @Test
    fun `light radius expands cleanly over ring progress`() {
        assertEquals(90f, TactileMath.computeLightRadius(200f, 0f), 0.001f)
        assertEquals(210f, TactileMath.computeLightRadius(200f, 1f), 0.001f)
        assertEquals(1f, TactileMath.computeLightRadius(0f, 0f), 0.001f)
    }
}
