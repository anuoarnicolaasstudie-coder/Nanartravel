package nl.nanartravel.app.ui.liquid

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.shadow.InnerShadowPainter
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import nl.nanartravel.app.ui.components.LocalNanarPowerState
import nl.nanartravel.app.ui.design.LocalReducedMotion
import nl.nanartravel.app.ui.glass.GlassIntensity
import nl.nanartravel.app.ui.glass.LocalGlassIntensity
import nl.nanartravel.app.ui.motion.AmbientClock
import nl.nanartravel.app.ui.motion.LocalAmbientClock

/**
 * Applies liquid glass optics in the draw phase over [state] (recorded by [Modifier.liquefiable]).
 * Pass `state = null` for glass without backdrop sampling (e.g., controls floating over a map).
 */
fun Modifier.liquid(
    state: LiquidState?,
    block: LiquidScope.() -> Unit,
): Modifier = this then LiquidElement(state, block)

private data class LiquidElement(
    val state: LiquidState?,
    val block: LiquidScope.() -> Unit,
) : ModifierNodeElement<LiquidNode>() {
    override fun create() = LiquidNode(state, block)

    override fun update(node: LiquidNode) {
        node.updateState(state)
        node.block = block
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "liquid"
    }
}

private class LiquidNode(
    var state: LiquidState?,
    var block: LiquidScope.() -> Unit,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {

    private val scope = LiquidScope()
    private val effectKey = FloatArray(19) { Float.NaN }
    private var backdropLayer: GraphicsLayer? = null
    private var layerLeft = 0f
    private var layerTop = 0f
    private var layerScale = 0.5f

    private val outlinePath = Path()
    private var cachedOutline: Outline? = null
    private var cachedRadii = floatArrayOf(0f, 0f, 0f, 0f)
    private var cachedSize = Size.Unspecified
    private var cachedShape: Shape? = null
    private var cachedDir: LayoutDirection? = null

    private var innerShadowPainter: InnerShadowPainter? = null
    private var innerShadowShape: Shape? = null
    private val rimDrawer = RimDrawer()
    private var unsubscribeClock: (() -> Unit)? = null

    override fun onAttach() {
        updateClockSubscription()
    }

    fun updateState(next: LiquidState?) {
        if (state === next) return
        state = next
        if (isAttached) updateClockSubscription()
    }

    private fun updateClockSubscription() {
        if (state != null && unsubscribeClock == null) {
            unsubscribeClock = currentValueOf(LocalAmbientClock).subscribe()
        } else if (state == null && unsubscribeClock != null) {
            unsubscribeClock?.invoke()
            unsubscribeClock = null
        }
    }

    override fun onDetach() {
        unsubscribeClock?.invoke()
        unsubscribeClock = null
        releaseBackdropLayer()
    }

    private fun releaseBackdropLayer() {
        backdropLayer?.let { currentValueOf(LocalGraphicsContext).releaseGraphicsLayer(it) }
        backdropLayer = null
        effectKey.fill(Float.NaN)
    }

    override fun ContentDrawScope.draw() {
        scope.reset()
        scope.block()
        val a = scope.alpha.coerceIn(0f, 1f)
        if (a <= 0.005f) {
            drawContent()
            return
        }
        val outline = resolveOutline(scope.shape)
        val lowPower = currentValueOf(LocalNanarPowerState).isLowPowerEffective ||
            currentValueOf(LocalInspectionMode)
        val reducedMotion = currentValueOf(LocalReducedMotion)
        val still = lowPower || reducedMotion
        val intensity = currentValueOf(LocalGlassIntensity)
        val clock = if (still) AmbientClock.Still else currentValueOf(LocalAmbientClock)
        val light = currentValueOf(LocalLiquidLight)
        val lightAngle = if (still) 45f else light.angleDegrees(clock)
        val lightDir = if (still) DefaultLightDir else light.direction(clock)

        if (!lowPower && state != null) {
            val layer = prepareBackdropLayer(state!!, intensity, lightDir, allowBulge = !reducedMotion)
            if (layer != null) {
                clipPath(outlinePath) {
                    translate(layerLeft, layerTop) {
                        scale(1f / layerScale, 1f / layerScale, Offset.Zero) { drawLayer(layer) }
                    }
                }
                drawOutline(outline, scaleTint(scope.tint, intensity), alpha = a)
            } else {
                drawOutline(outline, resolveFallbackTint(scope), alpha = a)
            }
        } else if (!lowPower) {
            releaseBackdropLayer()
            drawOutline(outline, scaleTint(scope.tint, intensity), alpha = a)
        } else {
            releaseBackdropLayer()
            drawOutline(outline, resolveFallbackTint(scope), alpha = a)
        }

        with(resolveInnerShadow(scope.shape)) { draw(size, alpha = a) }
        val fallbackDebug = scope.debugRim && (lowPower || state == null)
        rimDrawer.draw(this, outlinePath, lightAngle, scope.edge, a, fallbackDebug)
        drawContent()
    }

    private fun ContentDrawScope.resolveOutline(shape: Shape): Outline {
        val cached = cachedOutline
        if (cached != null && cachedShape == shape && cachedSize == size && cachedDir == layoutDirection) {
            return cached
        }
        val fresh = shape.createOutline(size, layoutDirection, this)
        cachedOutline = fresh
        cachedShape = shape
        cachedSize = size
        cachedDir = layoutDirection
        outlinePath.rewind()
        outlinePath.addOutline(fresh)
        cachedRadii = extractCornerRadii(fresh, outlinePath, size)
        return fresh
    }

    private fun resolveInnerShadow(shape: Shape): InnerShadowPainter {
        val existing = innerShadowPainter
        if (existing != null && innerShadowShape == shape) return existing
        val created = currentValueOf(LocalGraphicsContext).shadowContext.createInnerShadowPainter(
            shape,
            Shadow(radius = 8.dp, color = Color.White.copy(alpha = 0.16f), offset = DpOffset(0.dp, 1.dp)),
        )
        innerShadowPainter = created
        innerShadowShape = shape
        return created
    }

    private fun ContentDrawScope.prepareBackdropLayer(
        liquidState: LiquidState,
        intensity: GlassIntensity,
        lightDir: Offset,
        allowBulge: Boolean,
    ): GraphicsLayer? {
        val source = liquidState.layer ?: return null
        val sourceCoords = liquidState.sourceCoordinates?.takeIf { it.isAttached } ?: return null
        val selfCoords = requireLayoutCoordinates().takeIf { it.isAttached } ?: return null
        val centerInSource = sourceCoords.localPositionOf(selfCoords, Offset(size.width * 0.5f, size.height * 0.5f))
        val origin = Offset(size.width * 0.5f - centerInSource.x, size.height * 0.5f - centerInSource.y)

        val scaledFrost = scaleFrost(scope.frost, intensity)
        val scale = downsampleForFrost(scaledFrost)
        val blurPx = scaledFrost.toPx()
        val left = floor(max(-blurPx, origin.x))
        val top = floor(max(-blurPx, origin.y))
        val right = ceil(min(size.width + blurPx, origin.x + sourceCoords.size.width))
        val bottom = ceil(min(size.height + blurPx, origin.y + sourceCoords.size.height))
        if (right <= left || bottom <= top) return null

        val layer = backdropLayer ?: currentValueOf(LocalGraphicsContext).createGraphicsLayer().also { backdropLayer = it }
        layerScale = scale
        layerLeft = left
        layerTop = top
        applyEffect(layer, scale, blurPx * scale, left, top, intensity, lightDir, allowBulge)

        val scaledW = max(1, ceil((right - left) * scale).toInt())
        val scaledH = max(1, ceil((bottom - top) * scale).toInt())
        layer.topLeft = IntOffset.Zero
        layer.record(size = IntSize(scaledW, scaledH)) {
            scale(scale, scale, Offset.Zero) {
                translate(origin.x - left, origin.y - top) { drawLayer(source) }
            }
        }
        return layer
    }

    private fun ContentDrawScope.applyEffect(
        layer: GraphicsLayer,
        s: Float,
        scaledBlurPx: Float,
        left: Float,
        top: Float,
        intensity: GlassIntensity,
        lightDir: Offset,
        allowBulge: Boolean,
    ) {
        val x0 = -left * s
        val y0 = -top * s
        val x1 = x0 + size.width * s
        val y1 = y0 + size.height * s
        val refraction = scaleRefraction(scope.refraction, intensity)
        val pressState = scope.press
        val pressAmt = if (allowBulge && pressState != null && pressState.isActive) pressState.strength.value else 0f
        val px = if (pressAmt > 0.001f) x0 + pressState!!.x.floatValue * s else 0f
        val py = if (pressAmt > 0.001f) y0 + pressState!!.y.floatValue * s else 0f
        val debug = if (scope.debugRim) 1f else 0f

        val key = floatArrayOf(
            scaledBlurPx, refraction, scope.curve, scope.dispersion, scope.saturation, scope.edge,
            x0, y0, x1, y1, cachedRadii[0] * s, cachedRadii[1] * s, cachedRadii[2] * s, cachedRadii[3] * s,
            lightDir.x, lightDir.y, px, py, pressAmt + debug * 100f,
        )
        if (key.contentEquals(effectKey)) return
        key.copyInto(effectKey)

        val rect = floatArrayOf(x0, y0, x1, y1)
        val scaledRadii = floatArrayOf(cachedRadii[0] * s, cachedRadii[1] * s, cachedRadii[2] * s, cachedRadii[3] * s)
        val blur = if (scaledBlurPx >= 0.5f) {
            android.graphics.RenderEffect.createBlurEffect(scaledBlurPx, scaledBlurPx, android.graphics.Shader.TileMode.CLAMP)
        } else {
            null
        }
        layer.renderEffect = LiquidShader.createEffect(
            rect = rect,
            radii = scaledRadii,
            refraction = refraction,
            curve = scope.curve,
            dispersion = scope.dispersion,
            saturation = scope.saturation,
            edge = scope.edge,
            lightDir = lightDir,
            pressPos = Offset(px, py),
            pressAmt = pressAmt,
            pressRadiusPx = 24.dp.toPx() * s,
            debugRim = scope.debugRim,
            blur = blur,
        ).asComposeRenderEffect()
    }

    private companion object {
        val DefaultLightDir = Offset(0.7071f, 0.7071f)
    }
}
