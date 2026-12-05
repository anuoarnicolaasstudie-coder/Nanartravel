package nl.nanartravel.app.ui.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ContainerMorphMathTest {

    private fun renderedWorldRect(
        frame: ContainerMorphFrame,
        containerTopLeftInRoot: Offset,
        containerSize: Size,
    ): Rect {
        val pivotLocalX = containerSize.width * frame.pivotX
        val pivotLocalY = containerSize.height * frame.pivotY
        val pivotWorldX = containerTopLeftInRoot.x + pivotLocalX + frame.translationX
        val pivotWorldY = containerTopLeftInRoot.y + pivotLocalY + frame.translationY
        val left = pivotWorldX + (frame.clipRect.left - pivotLocalX) * frame.scaleX
        val right = pivotWorldX + (frame.clipRect.right - pivotLocalX) * frame.scaleX
        val top = pivotWorldY + (frame.clipRect.top - pivotLocalY) * frame.scaleY
        val bottom = pivotWorldY + (frame.clipRect.bottom - pivotLocalY) * frame.scaleY
        return Rect(left, top, right, bottom)
    }

    @Test
    fun nullOrEmptyOriginReturnsSettledFrame() {
        val sheetSize = Size(1032f, 1100f)
        val settledSheet = ContainerMorphMath.computeSheet(0.4f, null, Offset(24f, 1100f), sheetSize, 84f)
        assertTrue(settledSheet.isSettled)
        assertEquals(84f, settledSheet.cornerRadiusPx, 0.01f)
        assertEquals(1f, settledSheet.surfaceAlpha, 0.001f)

        val pageSize = Size(1080f, 2400f)
        val settledPage = ContainerMorphMath.computePage(0.4f, Rect.Zero, pageSize, 78f)
        assertTrue(settledPage.isSettled)
        assertEquals(0f, settledPage.cornerRadiusPx, 0.01f)
    }

    @Test
    fun sheetMorphStartsAtExactCircularAddButtonAndLandsAtSheetWithoutCornerSquash() {
        val addButton = Rect(left = 880f, top = 1960f, right = 1048f, bottom = 2128f)
        val sheetTopLeft = Offset(24f, 1080f)
        val sheetSize = Size(1032f, 1200f)
        val sheetRadius = 84f

        val start = ContainerMorphMath.computeSheet(
            morph = 0.001f,
            originInRoot = addButton,
            sheetTopLeftInRoot = sheetTopLeft,
            sheetSize = sheetSize,
            sheetCornerRadiusPx = sheetRadius,
            sourceHandoff = true,
        )
        assertFalse(start.isSettled)
        val startWorld = renderedWorldRect(start, sheetTopLeft, sheetSize)
        assertEquals(addButton.left, startWorld.left, 2f)
        assertEquals(addButton.top, startWorld.top, 2f)
        assertEquals(addButton.width, startWorld.width, 4f)
        assertEquals(addButton.height, startWorld.height, 4f)
        assertEquals(addButton.width * 0.5f, start.cornerRadiusPx, 1f)
        assertEquals(1f, start.scaleX, 0.001f)
        assertEquals(1f, start.scaleY, 0.001f)

        val mid = ContainerMorphMath.computeSheet(0.5f, addButton, sheetTopLeft, sheetSize, sheetRadius, sourceHandoff = true)
        assertEquals(1f, mid.scaleX, 0.001f)
        assertEquals(1f, mid.scaleY, 0.001f)
        assertEquals(1f, mid.surfaceAlpha, 0.001f)
        assertTrue("edge bloom peaks mid-flight", mid.edgeBloom > 0.99f)

        val end = ContainerMorphMath.computeSheet(1f, addButton, sheetTopLeft, sheetSize, sheetRadius, sourceHandoff = true)
        assertTrue(end.isSettled)
        assertEquals(0f, end.translationX, 0.01f)
        assertEquals(0f, end.translationY, 0.01f)
        assertEquals(sheetRadius, end.cornerRadiusPx, 0.01f)

        val overshoot = ContainerMorphMath.computeSheet(1.04f, addButton, sheetTopLeft, sheetSize, sheetRadius, sourceHandoff = true)
        val overWorld = renderedWorldRect(overshoot, sheetTopLeft, sheetSize)
        assertTrue("overshoot breathes subtly wider", overWorld.width > sheetSize.width)
        assertEquals(1f, overshoot.surfaceAlpha, 0.001f)
        assertEquals(1f, overshoot.contentAlpha, 0.001f)
    }

    @Test
    fun optionsCapsuleClosingDissolvesContentEarlyWhileGlassStaysSolidDownToButton() {
        val optionsPill = Rect(left = 720f, top = 1900f, right = 1020f, bottom = 2020f)
        val sheetTopLeft = Offset(24f, 360f)
        val sheetSize = Size(1032f, 1920f)

        val atZero = ContainerMorphMath.computeSheet(0f, optionsPill, sheetTopLeft, sheetSize, 84f, closing = true, sourceHandoff = true)
        val zeroWorld = renderedWorldRect(atZero, sheetTopLeft, sheetSize)
        assertEquals(optionsPill.left, zeroWorld.left, 0.05f)
        assertEquals(optionsPill.top, zeroWorld.top, 0.05f)
        assertEquals(optionsPill.width, zeroWorld.width, 0.05f)
        assertEquals(optionsPill.height, zeroWorld.height, 0.05f)
        assertEquals(60f, atZero.cornerRadiusPx, 0.05f)

        val nearLanding = ContainerMorphMath.computeSheet(0.18f, optionsPill, sheetTopLeft, sheetSize, 84f, closing = true, sourceHandoff = true)
        assertEquals("glass stays solid during final condense into pill", 1f, nearLanding.surfaceAlpha, 0.001f)
        assertEquals("text dissolves before shrinking into tiny pill", 0f, nearLanding.contentAlpha, 0.001f)

        // 4-edge containment: whenever sheet content is visible, scaled content never gets guillotined by clipRect.
        for (closing in listOf(false, true)) {
            for (m in listOf(0.20f, 0.30f, 0.40f, 0.55f, 0.70f, 0.85f, 0.95f)) {
                val f = ContainerMorphMath.computeSheet(m, optionsPill, sheetTopLeft, sheetSize, 84f, closing = closing, sourceHandoff = true)
                if (f.contentAlpha <= 0f) continue
                val px = sheetSize.width * f.pivotX
                val py = sheetSize.height * f.pivotY
                val cLeft = px - px * f.contentScale
                val cRight = px + (sheetSize.width - px) * f.contentScale
                val cTop = py - py * f.contentScale
                val cBottom = py + (sheetSize.height - py) * f.contentScale
                assertTrue("closing=$closing m=$m left $cLeft >= ${f.clipRect.left}", cLeft >= f.clipRect.left - 0.5f)
                assertTrue("closing=$closing m=$m right $cRight <= ${f.clipRect.right}", cRight <= f.clipRect.right + 0.5f)
                assertTrue("closing=$closing m=$m top $cTop >= ${f.clipRect.top}", cTop >= f.clipRect.top - 0.5f)
                assertTrue("closing=$closing m=$m bottom $cBottom <= ${f.clipRect.bottom}", cBottom <= f.clipRect.bottom + 0.5f)
            }
        }
    }

    @Test
    fun originLargerThanSheetNeverCrashesAndMatchesOriginBounds() {
        val wideOrigin = Rect(left = 0f, top = 600f, right = 900f, bottom = 720f)
        val compactSheet = Size(600f, 500f)
        val frame = ContainerMorphMath.computeSheet(0f, wideOrigin, Offset(150f, 400f), compactSheet, 84f)
        val world = renderedWorldRect(frame, Offset(150f, 400f), compactSheet)
        assertEquals(wideOrigin.width, world.width, 0.1f)
        assertTrue(frame.clipRect.width <= compactSheet.width + 0.01f)
    }

    @Test
    fun pageMorphExpandsFromExactJourneyCardAndReRoundsOnPredictiveBackPeel() {
        val card = Rect(left = 48f, top = 760f, right = 1032f, bottom = 1020f)
        val pageSize = Size(1080f, 2400f)
        val cardRadius = 78f

        val start = ContainerMorphMath.computePage(0f, card, pageSize, cardRadius, sourceHandoff = true)
        val startWorld = renderedWorldRect(start, Offset.Zero, pageSize)
        assertEquals(card.left, startWorld.left, 0.05f)
        assertEquals(card.top, startWorld.top, 0.05f)
        assertEquals(card.width, startWorld.width, 0.05f)
        assertEquals(card.height, startWorld.height, 0.05f)
        assertEquals(cardRadius, start.cornerRadiusPx, 0.05f)

        val peel = ContainerMorphMath.computePage(0.90f, card, pageSize, cardRadius, sourceHandoff = true)
        assertFalse(peel.isSettled)
        assertTrue("rounded corners reappear on predictive back peel (${peel.cornerRadiusPx})", peel.cornerRadiusPx > 20f)

        val end = ContainerMorphMath.computePage(1f, card, pageSize, cardRadius, sourceHandoff = true)
        assertTrue(end.isSettled)
        assertEquals(0f, end.cornerRadiusPx, 0.01f)

        val closeHalf = ContainerMorphMath.computePage(0.50f, card, pageSize, cardRadius, closing = true, sourceHandoff = true)
        assertEquals("page chrome dissolves before shrinking tight into card", 0f, closeHalf.contentAlpha, 0.001f)
    }

    @Test
    fun sourceHandoffHasFullSurfaceAlphaAtThresholdAndAnimatingPreventsMidOvershootSettleFlash() {
        val pill = Rect(left = 880f, top = 1960f, right = 1048f, bottom = 2128f)
        val sheetTopLeft = Offset(24f, 1080f)
        val sheetSize = Size(1032f, 1200f)

        // Right above handoff threshold (0.002 > 0.001), glass is already 100% opaque -> zero blink when source hides.
        val justAboveSheet = ContainerMorphMath.computeSheet(
            morph = 0.002f,
            originInRoot = pill,
            sheetTopLeftInRoot = sheetTopLeft,
            sheetSize = sheetSize,
            sheetCornerRadiusPx = 84f,
            sourceHandoff = true,
        )
        assertEquals(1f, justAboveSheet.surfaceAlpha, 0.001f)
        val atZeroSheet = ContainerMorphMath.computeSheet(
            morph = 0.001f,
            originInRoot = pill,
            sheetTopLeftInRoot = sheetTopLeft,
            sheetSize = sheetSize,
            sheetCornerRadiusPx = 84f,
            sourceHandoff = true,
        )
        assertEquals(0f, atZeroSheet.surfaceAlpha, 0.001f)

        val card = Rect(left = 48f, top = 760f, right = 1032f, bottom = 1020f)
        val pageSize = Size(1080f, 2400f)
        val justAbovePage = ContainerMorphMath.computePage(0.002f, card, pageSize, 78f, sourceHandoff = true)
        assertEquals(1f, justAbovePage.surfaceAlpha, 0.001f)

        // While spring is still running and crosses morph=1.0005 on the way to overshoot, never flash isSettled=true.
        val crossingSheet = ContainerMorphMath.computeSheet(
            morph = 1.0005f,
            originInRoot = pill,
            sheetTopLeftInRoot = sheetTopLeft,
            sheetSize = sheetSize,
            sheetCornerRadiusPx = 84f,
            sourceHandoff = true,
            isAnimating = true,
        )
        assertFalse("sheet must not flash settled mid-spring", crossingSheet.isSettled)

        val crossingPage = ContainerMorphMath.computePage(
            morph = 1.0005f,
            originInRoot = card,
            pageSize = pageSize,
            originCornerRadiusPx = 78f,
            sourceHandoff = true,
            isAnimating = true,
        )
        assertFalse("page must not flash settled mid-spring", crossingPage.isSettled)
    }

    @Test
    fun quantizedClipCacheReusesWithinHalfPixelAndInvalidatesOnMove() {
        val cache = QuantizedRoundRectClipCache()
        val a = cache.forRect(Rect(10f, 20f, 210f, 320f), 40f)
        val b = cache.forRect(Rect(10.1f, 20.1f, 210.1f, 320.1f), 40.1f)
        val c = cache.forRect(Rect(12f, 20f, 210f, 320f), 40f)
        assertSame(a, b)
        assertNotSame(a, c)
    }
}
