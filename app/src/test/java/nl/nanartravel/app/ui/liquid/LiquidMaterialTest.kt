package nl.nanartravel.app.ui.liquid

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.design.UiDesignStyle
import nl.nanartravel.app.ui.motion.AmbientClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidMaterialTest {

    @Test
    fun allPresetsStayWithinGuideRanges() {
        LiquidMaterial.entries.forEach { m ->
            assertTrue("${m.name} frost out of range", m.frost in 0.dp..32.dp)
            assertTrue("${m.name} refraction out of range", m.refraction in 0f..0.25f)
            assertTrue("${m.name} curve out of range", m.curve in 0f..0.5f)
            assertTrue("${m.name} edge out of range", m.edge in 0f..0.3f)
            assertTrue("${m.name} saturation out of range", m.saturation in 1f..1.6f)
            assertTrue("${m.name} dispersion out of range", m.dispersion in 0f..0.1f)
        }
    }

    @Test
    fun presetsMatchSpecificationTable() {
        assertEquals(18.dp, LiquidMaterial.Chrome.frost)
        assertEquals(0.10f, LiquidMaterial.Chrome.refraction, 0.0001f)
        assertEquals(1.10f, LiquidMaterial.Chrome.saturation, 0.0001f)
        assertEquals(14.dp, LiquidMaterial.Dock.frost)
        assertEquals(0.06f, LiquidMaterial.Dock.refraction, 0.0001f)
        assertEquals(12.dp, LiquidMaterial.Panel.frost)
        assertEquals(6.dp, LiquidMaterial.Control.frost)
        assertEquals(1.dp, LiquidMaterial.Lens.frost)
        assertEquals(0.18f, LiquidMaterial.Lens.refraction, 0.0001f)
        assertEquals(28.dp, LiquidMaterial.Sheet.frost)
        assertEquals(0.03f, LiquidMaterial.Sheet.refraction, 0.0001f)
    }

    @Test
    fun intensityScalingClampsSafely() {
        assertEquals(0.dp, scaleFrost((-4).dp, GlassIntensity.CLEAR))
        assertEquals(40.dp, scaleFrost(50.dp, GlassIntensity.FROSTED))
        assertEquals(0f, scaleRefraction(-0.1f, GlassIntensity.CLEAR), 0.0001f)
        assertEquals(0.25f, scaleRefraction(0.30f, GlassIntensity.CLEAR), 0.0001f)

        val highAlphaTint = Color(0xFF1C1C21).copy(alpha = 0.90f)
        val frostedAlpha = scaleTint(highAlphaTint, GlassIntensity.FROSTED).alpha
        assertTrue("frosted alpha clamped <= 0.97f", frostedAlpha <= 0.97f)
        assertEquals(0.97f, frostedAlpha, 0.005f)
        assertEquals(0.90f, scaleTint(highAlphaTint, GlassIntensity.BALANCED).alpha, 0.005f)
    }

    @Test
    fun downsampleRuleSplitsAtSixteenDp() {
        assertEquals(0.5f, downsampleForFrost(1.dp), 0.0001f)
        assertEquals(0.5f, downsampleForFrost(10.dp), 0.0001f)
        assertEquals(0.5f, downsampleForFrost(14.dp), 0.0001f)
        assertEquals(0.5f, downsampleForFrost(16.dp), 0.0001f)
        assertEquals(0.25f, downsampleForFrost(16.1.dp), 0.0001f)
        assertEquals(0.25f, downsampleForFrost(28.dp), 0.0001f)
    }

    @Test
    fun scopeMaterialHelperCopiesPreset() {
        val scope = LiquidScope()
        scope.material(LiquidMaterial.Lens)
        assertEquals(LiquidMaterial.Lens.frost, scope.frost)
        assertEquals(LiquidMaterial.Lens.refraction, scope.refraction, 0.0001f)
        assertEquals(LiquidMaterial.Lens.curve, scope.curve, 0.0001f)
        assertEquals(LiquidMaterial.Lens.edge, scope.edge, 0.0001f)
        assertEquals(LiquidMaterial.Lens.saturation, scope.saturation, 0.0001f)
        assertEquals(LiquidMaterial.Lens.dispersion, scope.dispersion, 0.0001f)
    }

    @Test
    fun lightDirectionAndSteppedScrollSweepStayConsistent() {
        val light = LiquidLight()
        var scrollPx = 0f
        light.scrollSource = { scrollPx }
        val angle0 = light.angleDegrees(AmbientClock.Still)
        scrollPx = 4f
        assertEquals(angle0, light.angleDegrees(AmbientClock.Still), 0.0001f)
        scrollPx = 500f
        val angleScrolled = light.angleDegrees(AmbientClock.Still)
        assertTrue("large scroll shifts light angle", angleScrolled != angle0)
        assertEquals(light.direction(AmbientClock.Still), light.directionFor(angleScrolled))
    }

    @Test
    fun pressStateStaysInactiveAtZeroStrengthDespitePosition() {
        val press = LiquidPressState()
        press.setPosition(42f, 84f)
        assertFalse(press.isActive)
        press.clearPosition()
        assertFalse(press.isActive)
    }

    @Test
    fun scopeResetRestoresInnerShadowFlag() {
        val scope = LiquidScope()
        assertTrue(scope.innerShadow)
        scope.innerShadow = false
        scope.reset()
        assertTrue(scope.innerShadow)
    }

    @Test
    fun scopeResetRestoresDropShadowFlag() {
        val scope = LiquidScope()
        assertTrue(scope.dropShadow)
        scope.dropShadow = false
        scope.reset()
        assertTrue(scope.dropShadow)
    }

    @Test
    fun scopeResetRestoresShadowAndRimAlphas() {
        val scope = LiquidScope()
        assertEquals(1f, scope.shadowAlpha, 0.0001f)
        assertEquals(1f, scope.rimAlpha, 0.0001f)
        scope.shadowAlpha = 0.2f
        scope.rimAlpha = 0f
        scope.reset()
        assertEquals(1f, scope.shadowAlpha, 0.0001f)
        assertEquals(1f, scope.rimAlpha, 0.0001f)
    }

    @Test
    fun resolveFallbackTintEnforcesOpaqueSurfacesWithNoBackdropBleed() {
        val scope = LiquidScope()
        scope.tint = Color(0xFF0A1F22).copy(alpha = 0.60f)
        scope.fallbackTint = Color(0xFF0A1F22).copy(alpha = 0.94f)
        val resolved = resolveFallbackTint(scope)
        assertEquals(1f, resolved.alpha, 0.0001f)
        assertEquals(Color(0xFF0A1F22), resolved)

        scope.reset()
        scope.tint = Color(0xFF1C1C21).copy(alpha = 0.50f)
        val fromTint = resolveFallbackTint(scope)
        assertEquals(1f, fromTint.alpha, 0.0001f)
        assertEquals(Color(0xFF1C1C21), fromTint)

        scope.reset()
        scope.tint = Color.Transparent
        assertEquals(Color.Transparent, resolveFallbackTint(scope))
    }

    @Test
    fun blurredGlassOpticalParamsDisableRefractionAndUseHeavyBlur() {
        LiquidMaterial.entries.forEach { m ->
            val liquid = resolveOpticalParams(m, UiDesignStyle.LIQUID_GLASS)
            assertEquals(m.frost, liquid.frost)
            assertEquals(m.refraction, liquid.refraction, 0.0001f)
            assertEquals(m.curve, liquid.curve, 0.0001f)
            assertEquals(m.edge, liquid.edge, 0.0001f)
            assertEquals(m.saturation, liquid.saturation, 0.0001f)
            assertEquals(m.dispersion, liquid.dispersion, 0.0001f)

            val blurred = resolveOpticalParams(m, UiDesignStyle.BLURRED_GLASS)
            assertEquals("${m.name} refraction must be 0", 0f, blurred.refraction, 0.0001f)
            assertEquals("${m.name} curve must be 0", 0f, blurred.curve, 0.0001f)
            assertEquals("${m.name} edge must be 0", 0f, blurred.edge, 0.0001f)
            assertEquals("${m.name} dispersion must be 0", 0f, blurred.dispersion, 0.0001f)
            if (m != LiquidMaterial.Lens) {
                assertTrue("${m.name} frost should be >= 18.dp", blurred.frost >= 18.dp)
                assertEquals(0.25f, downsampleForFrost(blurred.frost), 0.0001f)
            } else {
                assertEquals(0.dp, blurred.frost)
            }
        }
    }
}
