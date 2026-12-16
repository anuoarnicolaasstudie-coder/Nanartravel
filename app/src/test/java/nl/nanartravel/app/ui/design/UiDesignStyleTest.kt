package nl.nanartravel.app.ui.design

import nl.nanartravel.app.ui.kit.lensRectFor
import nl.nanartravel.app.ui.motion.NanarSprings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiDesignStyleTest {

    @Test
    fun `blurred glass springs are taut and non-bouncy`() {
        val pairs = listOf(
            "snappyMicro" to (NanarSprings.snappyMicro<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.snappyMicro<Float>(UiDesignStyle.BLURRED_GLASS)),
            "bouncy" to (NanarSprings.bouncy<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.bouncy<Float>(UiDesignStyle.BLURRED_GLASS)),
            "fluidMorph" to (NanarSprings.fluidMorph<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.fluidMorph<Float>(UiDesignStyle.BLURRED_GLASS)),
            "liquidBubble" to (NanarSprings.liquidBubble<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.liquidBubble<Float>(UiDesignStyle.BLURRED_GLASS)),
            "liquidBubbleClose" to (NanarSprings.liquidBubbleClose<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.liquidBubbleClose<Float>(UiDesignStyle.BLURRED_GLASS)),
            "pageMorph" to (NanarSprings.pageMorph<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.pageMorph<Float>(UiDesignStyle.BLURRED_GLASS)),
            "pageMorphClose" to (NanarSprings.pageMorphClose<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.pageMorphClose<Float>(UiDesignStyle.BLURRED_GLASS)),
            "iconPop" to (NanarSprings.iconPop<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.iconPop<Float>(UiDesignStyle.BLURRED_GLASS)),
            "settle" to (NanarSprings.settle<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.settle<Float>(UiDesignStyle.BLURRED_GLASS)),
            "calm" to (NanarSprings.calm<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.calm<Float>(UiDesignStyle.BLURRED_GLASS)),
            "glide" to (NanarSprings.glide<Float>(UiDesignStyle.LIQUID_GLASS) to NanarSprings.glide<Float>(UiDesignStyle.BLURRED_GLASS)),
        )
        for ((name, specPair) in pairs) {
            val (liquid, blurred) = specPair
            assertTrue("$name blurred dampingRatio (${blurred.dampingRatio}) must be >= 0.85", blurred.dampingRatio >= 0.85f)
            assertTrue(
                "$name blurred dampingRatio (${blurred.dampingRatio}) should be >= liquid (${liquid.dampingRatio})",
                blurred.dampingRatio >= liquid.dampingRatio,
            )
            assertTrue(
                "$name blurred stiffness (${blurred.stiffness}) should be >= liquid (${liquid.stiffness})",
                blurred.stiffness >= liquid.stiffness,
            )
        }
    }

    @Test
    fun `blurred glass active tab pill has constant segment width with zero velocity stretch`() {
        val segWidth = 87.5f
        val height = 52f
        val inset = 5f
        for (pos in listOf(0f, 0.5f, 1f, 2.25f, 3f)) {
            val ltr = lensRectFor(pos, velocityTabsPerSec = 0f, segWidthPx = segWidth, heightPx = height, tabCount = 4, isRtl = false, insetPx = inset)
            val rtl = lensRectFor(pos, velocityTabsPerSec = 0f, segWidthPx = segWidth, heightPx = height, tabCount = 4, isRtl = true, insetPx = inset)
            assertEquals(segWidth, ltr.width, 0.001f)
            assertEquals(segWidth, rtl.width, 0.001f)
            assertEquals(height, ltr.height, 0.001f)
        }
    }
}
