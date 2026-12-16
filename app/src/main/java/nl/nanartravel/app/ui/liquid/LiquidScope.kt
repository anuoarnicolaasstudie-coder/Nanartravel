package nl.nanartravel.app.ui.liquid

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.design.UiDesignStyle
import nl.nanartravel.app.ui.design.isBlurredGlass

/** Draw-phase lens bubble specification rendered inside a host [Modifier.liquid] shader (e.g. nav bar pill). */
data class LiquidLensSpec(
    val rect: (Size) -> Rect,
    val lift: Float,
    val amount: Float = 1f,
)

/**
 * The six liquid glass material presets. All numbers match the Liquid One UI specification
 * and stay within the Android Liquid Glass guide ranges.
 */
enum class LiquidMaterial(
    val frost: Dp,
    val refraction: Float,
    val curve: Float,
    val edge: Float,
    val saturation: Float,
    val dispersion: Float,
) {
    Chrome(frost = 18.dp, refraction = 0.10f, curve = 0.25f, edge = 0.10f, saturation = 1.10f, dispersion = 0.04f),
    Dock(frost = 14.dp, refraction = 0.06f, curve = 0.18f, edge = 0.08f, saturation = 1.25f, dispersion = 0.03f),
    Panel(frost = 12.dp, refraction = 0.08f, curve = 0.22f, edge = 0.10f, saturation = 1.30f, dispersion = 0.04f),
    Control(frost = 6.dp, refraction = 0.14f, curve = 0.30f, edge = 0.14f, saturation = 1.35f, dispersion = 0.05f),
    Lens(frost = 1.dp, refraction = 0.18f, curve = 0.35f, edge = 0.15f, saturation = 1.40f, dispersion = 0.05f),
    Sheet(frost = 28.dp, refraction = 0.03f, curve = 0.12f, edge = 0.08f, saturation = 1.20f, dispersion = 0.02f),
}

/** Resolved per-frame optical parameters for a [LiquidMaterial] under a [UiDesignStyle]. */
data class ResolvedOpticalParams(
    val frost: Dp,
    val refraction: Float,
    val curve: Float,
    val edge: Float,
    val saturation: Float,
    val dispersion: Float,
)

fun resolveOpticalParams(material: LiquidMaterial, style: UiDesignStyle): ResolvedOpticalParams =
    if (!style.isBlurredGlass) {
        ResolvedOpticalParams(
            frost = material.frost,
            refraction = material.refraction,
            curve = material.curve,
            edge = material.edge,
            saturation = material.saturation,
            dispersion = material.dispersion,
        )
    } else {
        when (material) {
            LiquidMaterial.Chrome -> ResolvedOpticalParams(28.dp, 0f, 0f, 0f, 1.32f, 0f)
            LiquidMaterial.Dock -> ResolvedOpticalParams(26.dp, 0f, 0f, 0f, 1.30f, 0f)
            LiquidMaterial.Panel -> ResolvedOpticalParams(22.dp, 0f, 0f, 0f, 1.28f, 0f)
            LiquidMaterial.Control -> ResolvedOpticalParams(18.dp, 0f, 0f, 0f, 1.25f, 0f)
            LiquidMaterial.Lens -> ResolvedOpticalParams(0.dp, 0f, 0f, 0f, 1.00f, 0f)
            LiquidMaterial.Sheet -> ResolvedOpticalParams(30.dp, 0f, 0f, 0f, 1.22f, 0f)
        }
    }

/** Mutable draw-phase configuration scope for [Modifier.liquid]. */
class LiquidScope {
    var frost: Dp = LiquidMaterial.Dock.frost
    var refraction: Float = LiquidMaterial.Dock.refraction
    var curve: Float = LiquidMaterial.Dock.curve
    var edge: Float = LiquidMaterial.Dock.edge
    var saturation: Float = LiquidMaterial.Dock.saturation
    var dispersion: Float = LiquidMaterial.Dock.dispersion
    var shape: Shape = DefaultShape
    var fallbackTint: Color = Color.Unspecified
    var alpha: Float = 1f
    var shadowAlpha: Float = 1f
    var rimAlpha: Float = 1f
    var press: LiquidPressState? = null
    var innerShadow: Boolean = true
    var dropShadow: Boolean = true
    var cacheShadow: Boolean = true
    var debugRim: Boolean = false
    var lens: LiquidLensSpec? = null
    var blendState: LiquidState? = null
    var blend: Float = 1f

    private var _lumaRange: ClosedFloatingPointRange<Float> = 0f..1f
    private var isChrome: Boolean = false
    internal var hasExplicitLumaRange: Boolean = false
        private set
    internal var activeMaterial: LiquidMaterial = LiquidMaterial.Dock
        private set

    var tint: Color = Color.Transparent
        set(value) {
            field = value
            if (isChrome && !hasExplicitLumaRange) {
                _lumaRange = chromeLumaRange(value)
            }
        }

    var lumaRange: ClosedFloatingPointRange<Float>
        get() = _lumaRange
        set(value) {
            _lumaRange = value
            hasExplicitLumaRange = true
        }

    fun material(m: LiquidMaterial) {
        activeMaterial = m
        frost = m.frost
        refraction = m.refraction
        curve = m.curve
        edge = m.edge
        saturation = m.saturation
        dispersion = m.dispersion
        isChrome = m == LiquidMaterial.Chrome
        if (!hasExplicitLumaRange) {
            _lumaRange = if (isChrome) chromeLumaRange(tint) else 0f..1f
        }
    }

    fun applyMaterial(material: LiquidMaterial, tint: Color) {
        material(material)
        this.tint = tint
    }

    internal fun reset() {
        hasExplicitLumaRange = false
        material(LiquidMaterial.Dock)
        shape = DefaultShape
        tint = Color.Transparent
        fallbackTint = Color.Unspecified
        alpha = 1f
        shadowAlpha = 1f
        rimAlpha = 1f
        press = null
        innerShadow = true
        dropShadow = true
        cacheShadow = true
        debugRim = false
        lens = null
        blendState = null
        blend = 1f
        _lumaRange = 0f..1f
    }

    private fun chromeLumaRange(tint: Color): ClosedFloatingPointRange<Float> =
        if (tint.luminance() > 0.5f) 0.65f..1.0f else 0.0f..0.30f

    private companion object {
        val DefaultShape = RoundedCornerShape(28.dp)
    }
}

internal fun scaleFrost(frost: Dp, intensity: GlassIntensity): Dp =
    (frost.value * intensity.frostScale).coerceIn(0f, 40f).dp

internal fun scaleRefraction(refraction: Float, intensity: GlassIntensity): Float =
    (refraction * intensity.bendScale).coerceIn(0f, 0.25f)

internal fun scaleTint(tint: Color, intensity: GlassIntensity): Color =
    if (intensity == GlassIntensity.BALANCED) {
        tint
    } else {
        tint.copy(alpha = (tint.alpha * intensity.tintScale).coerceIn(0f, 0.97f))
    }

/** Downsamples backdrop recording: 0.5x up to 16 dp frost, 0.25x for heavier frost (sheets). */
internal fun downsampleForFrost(frost: Dp): Float = if (frost <= 16.dp) 0.5f else 0.25f
