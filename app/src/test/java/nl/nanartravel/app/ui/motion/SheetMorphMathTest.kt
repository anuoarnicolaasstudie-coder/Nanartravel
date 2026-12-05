package nl.nanartravel.app.ui.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetMorphMathTest {

    @Test
    fun nullOrEmptyOriginReturnsIdentity() {
        assertEquals(
            SheetMorphMath.Identity,
            SheetMorphMath.compute(0.3f, null, Offset(24f, 1200f), Size(1032f, 900f)),
        )
        assertEquals(
            SheetMorphMath.Identity,
            SheetMorphMath.compute(0.3f, Rect.Zero, Offset(24f, 1200f), Size(1032f, 900f)),
        )
    }

    @Test
    fun morphStartsAtOriginCenterWithPlushScaleAndSettlesToIdentity() {
        val origin = Rect(left = 720f, top = 1900f, right = 960f, bottom = 2020f)
        val sheetTopLeft = Offset(24f, 1200f)
        val sheetSize = Size(1032f, 1000f)

        val start = SheetMorphMath.compute(0f, origin, sheetTopLeft, sheetSize)
        assertTrue("scaleX stays >= 0.28 so corners stay plush", start.scaleX >= 0.28f && start.scaleX <= 0.92f)
        assertTrue("scaleY stays >= 0.22 so corners stay plush", start.scaleY >= 0.22f && start.scaleY <= 0.88f)
        val sheetCenterInRoot = sheetTopLeft + Offset(sheetSize.width * 0.5f, sheetSize.height * 0.5f)
        assertEquals(origin.center.x - sheetCenterInRoot.x, start.translationX, 0.01f)
        assertEquals(origin.center.y - sheetCenterInRoot.y, start.translationY, 0.01f)
        assertEquals(0f, start.surfaceAlpha, 0.001f)
        assertEquals(0f, start.contentAlpha, 0.001f)

        val end = SheetMorphMath.compute(1f, origin, sheetTopLeft, sheetSize)
        assertEquals(SheetMorphMath.Identity, end)

        val overshoot = SheetMorphMath.compute(1.02f, origin, sheetTopLeft, sheetSize)
        assertTrue("overshoot expands subtly past 1.0", overshoot.scaleX > 1f && overshoot.scaleY > 1f)
        assertEquals(1f, overshoot.surfaceAlpha, 0.001f)
        assertEquals(1f, overshoot.contentAlpha, 0.001f)
    }

    @Test
    fun closingMorphNeverBlacksOutContentBeforeSurfaceDissolves() {
        val origin = Rect(left = 40f, top = 1800f, right = 400f, bottom = 1920f)
        val sheetTopLeft = Offset(24f, 1100f)
        val sheetSize = Size(1032f, 1100f)

        val sixty = SheetMorphMath.compute(0.60f, origin, sheetTopLeft, sheetSize)
        assertEquals(1f, sixty.surfaceAlpha, 0.001f)
        assertEquals("content stays 100% opaque down to 60%", 1f, sixty.contentAlpha, 0.001f)

        val twentyFive = SheetMorphMath.compute(0.25f, origin, sheetTopLeft, sheetSize, closing = true)
        assertEquals(1f, twentyFive.surfaceAlpha, 0.001f)
        assertTrue("content still visible down to 25% so no black slab", twentyFive.contentAlpha > 0.2f)
        assertTrue("closing content softens with un-blur", twentyFive.contentBlurDp > 1f)
        assertEquals(0f, SheetMorphMath.contentBlurDpFor(0.95f, closing = false), 0.001f)
        assertEquals(0f, SheetMorphMath.contentBlurDpFor(1f, closing = true), 0.001f)

        val edgeMid = SheetMorphMath.edgeBloomFor(0.5f)
        assertTrue(edgeMid > 0.99f)
        assertEquals(0f, SheetMorphMath.edgeBloomFor(0f), 0.001f)
        assertEquals(0f, SheetMorphMath.edgeBloomFor(1f), 0.001f)
    }

    @Test
    fun pageOriginOffsetYClampsSafelyAcrossScreenPositions() {
        assertEquals(2000f, SheetMorphMath.pageOriginOffsetY(null, 2000f), 0.01f)
        assertEquals(360f, SheetMorphMath.pageOriginOffsetY(Rect(0f, 100f, 400f, 300f), 2000f), 0.01f)
        assertEquals(1000f, SheetMorphMath.pageOriginOffsetY(Rect(0f, 1000f, 400f, 1200f), 2000f), 0.01f)
        assertEquals(1440f, SheetMorphMath.pageOriginOffsetY(Rect(0f, 1900f, 400f, 2000f), 2000f), 0.01f)
    }
}
