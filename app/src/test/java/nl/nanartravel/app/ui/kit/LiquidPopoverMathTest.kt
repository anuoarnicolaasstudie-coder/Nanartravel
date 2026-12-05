package nl.nanartravel.app.ui.kit

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidPopoverMathTest {

    @Test
    fun resolveTargetRectPlacesAboveBottomRightAnchorAndClampsWithinViewport() {
        val viewport = Size(1080f, 2400f)
        val content = Size(1008f, 620f)
        val bellAnchor = Rect(left = 920f, top = 2160f, right = 1040f, bottom = 2280f)

        val target = LiquidPopoverMath.resolveTargetRect(
            containerSize = viewport,
            contentSize = content,
            anchorLocal = bellAnchor,
            placement = LiquidPopoverPlacement.Auto,
            gapPx = 30f,
            marginPx = 36f,
            topInsetPx = 120f,
            bottomInsetPx = 80f,
        )
        assertEquals(36f, target.left, 0.01f)
        assertEquals(1044f, target.right, 0.01f)
        assertEquals(bellAnchor.top - 30f, target.bottom, 0.01f)
        assertEquals(bellAnchor.top - 30f - 620f, target.top, 0.01f)
    }

    @Test
    fun resolveTargetRectFlipsBelowWhenAnchorIsNearTopOfScreen() {
        val viewport = Size(1080f, 2400f)
        val content = Size(480f, 360f)
        val topAnchor = Rect(left = 860f, top = 140f, right = 980f, bottom = 260f)

        val target = LiquidPopoverMath.resolveTargetRect(
            containerSize = viewport,
            contentSize = content,
            anchorLocal = topAnchor,
            placement = LiquidPopoverPlacement.Auto,
            gapPx = 24f,
            marginPx = 36f,
            topInsetPx = 120f,
            bottomInsetPx = 80f,
        )
        assertEquals(topAnchor.bottom + 24f, target.top, 0.01f)
        assertTrue(target.right <= viewport.width - 36f + 0.01f)
        assertTrue(target.left >= 36f - 0.01f)
    }

    @Test
    fun computeFrameMorphsFromCircularAnchorBubbleToSquircleCardWithoutBlackout() {
        val bellAnchor = Rect(left = 920f, top = 2160f, right = 1040f, bottom = 2280f)
        val target = Rect(left = 36f, top = 1510f, right = 1044f, bottom = 2130f)
        val cardRadius = 78f

        val start = LiquidPopoverMath.computeFrame(0f, bellAnchor, target, cardRadius)
        assertEquals(bellAnchor.left, start.rect.left, 0.01f)
        assertEquals(bellAnchor.top, start.rect.top, 0.01f)
        assertEquals(bellAnchor.width, start.rect.width, 0.01f)
        assertEquals(bellAnchor.height, start.rect.height, 0.01f)
        assertEquals(bellAnchor.width * 0.5f, start.cornerRadiusPx, 0.01f)
        assertEquals(0f, start.surfaceAlpha, 0.001f)
        assertEquals(0f, start.contentAlpha, 0.001f)
        assertEquals(0f, start.edgeBloom, 0.001f)
        assertTrue("pivot pins to bottom-right bell corner", start.pivotFractionX > 0.85f && start.pivotFractionY >= 0.99f)

        val mid = LiquidPopoverMath.computeFrame(0.5f, bellAnchor, target, cardRadius)
        assertTrue(mid.rect.width > bellAnchor.width && mid.rect.width < target.width)
        assertTrue(mid.rect.height > bellAnchor.height && mid.rect.height < target.height)
        assertEquals(1f, mid.surfaceAlpha, 0.001f)
        assertTrue("content visible mid-flight", mid.contentAlpha in 0.5f..0.75f)
        assertTrue("content softly blurred mid-open", mid.contentBlurDp > 2.5f)
        assertTrue("specular bloom peaks at midpoint", mid.edgeBloom > 0.99f)
        assertTrue("right edge stays glued toward bottom-right bell", mid.rect.right >= target.right - 25f)

        for (p in listOf(0.35f, 0.55f, 0.70f, 0.85f, 1.0f)) {
            val f = LiquidPopoverMath.computeFrame(p, bellAnchor, target, cardRadius)
            val pivotX = target.left + target.width * f.pivotFractionX + f.contentOffsetX
            val pivotY = target.top + target.height * f.pivotFractionY + f.contentOffsetY
            val contentLeft = pivotX - target.width * f.pivotFractionX * f.contentScale
            val contentRight = pivotX + target.width * (1f - f.pivotFractionX) * f.contentScale
            val contentTop = pivotY - target.height * f.pivotFractionY * f.contentScale
            val contentBottom = pivotY + target.height * (1f - f.pivotFractionY) * f.contentScale
            assertTrue("p=$p left ($contentLeft) stays inside droplet (${f.rect.left})", contentLeft >= f.rect.left - 0.5f)
            assertTrue("p=$p right ($contentRight) stays inside droplet (${f.rect.right})", contentRight <= f.rect.right + 0.5f)
            assertTrue("p=$p top ($contentTop) stays inside droplet (${f.rect.top})", contentTop >= f.rect.top - 0.5f)
            assertTrue("p=$p bottom ($contentBottom) stays inside droplet (${f.rect.bottom})", contentBottom <= f.rect.bottom + 0.5f)
        }
        val seventy = LiquidPopoverMath.computeFrame(0.70f, bellAnchor, target, cardRadius)
        assertTrue("optical focus-in blur still visible at p=0.70", seventy.contentBlurDp > 1.2f)

        val end = LiquidPopoverMath.computeFrame(1f, bellAnchor, target, cardRadius)
        assertEquals(target, end.rect)
        assertEquals(cardRadius, end.cornerRadiusPx, 0.01f)
        assertEquals(1f, end.surfaceAlpha, 0.001f)
        assertEquals(1f, end.contentAlpha, 0.001f)
        assertEquals(1f, end.contentScale, 0.001f)
        assertEquals(0f, end.contentOffsetX, 0.01f)
        assertEquals(0f, end.contentOffsetY, 0.01f)
        assertEquals(0f, end.contentBlurDp, 0.001f)
        assertEquals(0f, end.edgeBloom, 0.001f)

        val overshoot = LiquidPopoverMath.computeFrame(1.04f, bellAnchor, target, cardRadius)
        assertTrue(overshoot.rect.width >= target.width)
        assertEquals(1f, overshoot.surfaceAlpha, 0.001f)
        assertEquals(1f, overshoot.contentAlpha, 0.001f)
        assertEquals(0f, overshoot.contentBlurDp, 0.001f)

        val union = LiquidPopoverMath.unionBounds(target, bellAnchor, overshootPadPx = 20f)
        assertTrue(union.left <= target.left - 20f + 0.01f)
        assertTrue(union.top <= target.top - 20f + 0.01f)
        assertTrue(union.bottom >= bellAnchor.bottom + 20f - 0.01f)
    }

    @Test
    fun morphAboveReplacesSourceCapsuleInPlaceAndCrossDissolvesSourceIcons() {
        val viewport = Size(1080f, 2400f)
        val content = Size(1008f, 640f)
        val capsuleAnchor = Rect(left = 680f, top = 2140f, right = 1044f, bottom = 2296f)

        val target = LiquidPopoverMath.resolveTargetRect(
            containerSize = viewport,
            contentSize = content,
            anchorLocal = capsuleAnchor,
            placement = LiquidPopoverPlacement.MorphAbove,
            gapPx = 0f,
            marginPx = 36f,
            topInsetPx = 120f,
            bottomInsetPx = 80f,
        )
        assertEquals("bottom baseline stays flush with source capsule", capsuleAnchor.bottom, target.bottom, 0.01f)
        assertEquals(capsuleAnchor.bottom - content.height, target.top, 0.01f)

        val openStart = LiquidPopoverMath.computeFrame(0.01f, capsuleAnchor, target, 78f, closing = false, sourceHandoff = true)
        assertEquals("glass surface takes ownership immediately", 1f, openStart.surfaceAlpha, 0.001f)
        assertTrue("source icons still visible at start", openStart.sourceContentAlpha > 0.9f)
        assertEquals(0f, openStart.contentAlpha, 0.001f)
        assertEquals(capsuleAnchor.bottom, openStart.rect.bottom, 0.5f)

        val mid = LiquidPopoverMath.computeFrame(0.5f, capsuleAnchor, target, 78f, closing = false, sourceHandoff = true)
        assertEquals(1f, mid.surfaceAlpha, 0.001f)
        assertEquals("source icons fully dissolved mid-flight", 0f, mid.sourceContentAlpha, 0.001f)
        assertTrue("popover content visible mid-flight", mid.contentAlpha > 0.5f)
        assertEquals("bottom edge remains anchored to capsule baseline", capsuleAnchor.bottom, mid.rect.bottom, 0.5f)

        val closingNearCapsule = LiquidPopoverMath.computeFrame(0.15f, capsuleAnchor, target, 78f, closing = true, sourceHandoff = true)
        assertEquals("glass stays solid as it condenses back into capsule", 1f, closingNearCapsule.surfaceAlpha, 0.001f)
        assertEquals("popover content finished dissolving", 0f, closingNearCapsule.contentAlpha, 0.001f)
        assertTrue("capsule icons materialize back inside shrinking pill", closingNearCapsule.sourceContentAlpha > 0.5f)
    }
}
