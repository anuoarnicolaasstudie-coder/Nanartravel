package nl.nanartravel.app.ui.liquid

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.shadow.DropShadowPainter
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
import androidx.compose.ui.layout.LayoutCoordinates
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import nl.nanartravel.app.ui.design.LocalNanarDesignColors
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.LocalReducedMotion
import nl.nanartravel.app.ui.design.LocalUiDesignStyle
import nl.nanartravel.app.ui.design.isBlurredGlass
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
    private val effectKey = FloatArray(32) { Float.NaN }
    private val pendingKey = FloatArray(32)
    private val rectArray = FloatArray(4)
    private val radiiArray = FloatArray(4)
    private val lensRectArray = FloatArray(4)
    private var cachedBlurPx = Float.NaN
    private var cachedBlurEffect: android.graphics.RenderEffect? = null
    private val blendPaint = Paint()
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
    private var cachedOutlineDensity = Float.NaN

    private var innerShadowPainter: InnerShadowPainter? = null
    private var innerShadowShape: Shape? = null
    private var innerShadowIsDark: Boolean? = null
    private var innerShadowDensity = Float.NaN
    private var lightTopInnerPainter: InnerShadowPainter? = null
    private var ambientShadowPainter: DropShadowPainter? = null
    private var contactShadowPainter: DropShadowPainter? = null
    private var dropShadowShape: Shape? = null
    private var dropShadowCompact: Boolean? = null
    private var dropShadowDensity = Float.NaN
    private val rimDrawer = RimDrawer()
    private val blurredRimDrawer = BlurredGlassRimDrawer()
    private var blurredShadowPainter: DropShadowPainter? = null
    private var blurredShadowShape: Shape? = null
    private var blurredShadowIsDark: Boolean? = null
    private var blurredShadowDensity = Float.NaN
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
        val layer = backdropLayer ?: return
        currentValueOf(LocalGraphicsContext).releaseGraphicsLayer(layer)
        backdropLayer = null
        effectKey.fill(Float.NaN)
        cachedBlurPx = Float.NaN
        cachedBlurEffect = null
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
        val designStyle = currentValueOf(LocalUiDesignStyle)
        val isBlurred = designStyle.isBlurredGlass
        val colors = currentValueOf(LocalNanarDesignColors)
        val isDark = colors.isDark
        if (isBlurred) {
            val optical = resolveOpticalParams(scope.activeMaterial, designStyle)
            scope.frost = optical.frost
            scope.refraction = optical.refraction
            scope.curve = optical.curve
            scope.edge = optical.edge
            scope.saturation = optical.saturation
            scope.dispersion = optical.dispersion
            if (scope.activeMaterial == LiquidMaterial.Chrome && !scope.hasExplicitLumaRange) {
                scope.lumaRange = if (isDark) 0f..0.24f else 0.70f..1.0f
            }
        }
        val lowPower = currentValueOf(LocalNanarPowerState).isLowPowerEffective ||
            currentValueOf(LocalInspectionMode)
        val reducedMotion = currentValueOf(LocalReducedMotion)
        val still = lowPower || reducedMotion || isBlurred
        val intensity = currentValueOf(LocalGlassIntensity)
        val clock = if (still) AmbientClock.Still else currentValueOf(LocalAmbientClock)
        val light = currentValueOf(LocalLiquidLight)
        val lightAngle = if (still) 45f else light.angleDegrees(clock)
        val lightDir = if (still) DefaultLightDir else light.directionFor(lightAngle)

        val sa = a * scope.shadowAlpha.coerceIn(0f, 1f)
        if (isBlurred) {
            if (!lowPower && scope.dropShadow && scope.activeMaterial != LiquidMaterial.Lens && sa > 0.005f) {
                drawBlurredDropShadow(
                    shape = scope.shape,
                    isDark = isDark,
                    cacheable = scope.cacheShadow,
                    alpha = sa,
                )
            }
        } else if (!isDark && scope.dropShadow && scope.edge > 0.001f && sa > 0.005f) {
            drawLightDropShadow(
                shape = scope.shape,
                compact = lowPower || scope.frost <= 2.dp,
                cacheable = scope.cacheShadow,
                alpha = sa,
            )
        }

        val lensSpec = if (isBlurred) null else scope.lens
        val hasShaderLens = (lensSpec?.amount ?: 0f) > 0.001f
        var drewFallbackLens = false
        val activeState = state
        if (!lowPower && activeState != null) {
            val layer = prepareBackdropLayer(
                liquidState = activeState,
                intensity = intensity,
                lightDir = lightDir,
                isDark = isDark,
                allowBulge = !reducedMotion && !isBlurred,
                activeLens = lensSpec,
            )
            if (layer != null) {
                layer.alpha = a
                clipPath(outlinePath) {
                    translate(layerLeft, layerTop) {
                        scale(1f / layerScale, 1f / layerScale, Offset.Zero) { drawLayer(layer) }
                    }
                }
                if (!hasShaderLens) {
                    drawOutline(outline, scaleTint(scope.tint, intensity), alpha = a)
                }
            } else {
                drawOutline(outline, resolveFallbackTint(scope), alpha = a)
                drewFallbackLens = true
            }
        } else if (!lowPower) {
            releaseBackdropLayer()
            drawOutline(outline, scaleTint(scope.tint, intensity), alpha = a)
            drewFallbackLens = true
        } else {
            releaseBackdropLayer()
            drawOutline(outline, resolveFallbackTint(scope), alpha = a)
            drewFallbackLens = true
        }
        if (drewFallbackLens && lensSpec != null) {
            clipPath(outlinePath) { drawFallbackLens(lensSpec, a, colors) }
        }

        if (!isBlurred && scope.innerShadow && !lowPower && sa > 0.005f) drawInnerShadows(scope.shape, isDark, sa)
        val ra = a * scope.rimAlpha.coerceIn(0f, 1f)
        val fallbackDebug = scope.debugRim && (lowPower || state == null)
        if (isBlurred) {
            if (ra > 0.005f || fallbackDebug) {
                blurredRimDrawer.draw(this, outlinePath, ra, isDark, fallbackDebug)
            }
        } else if (ra > 0.005f || fallbackDebug) {
            rimDrawer.draw(this, outlinePath, lightAngle, scope.edge, ra, fallbackDebug, isDark, lowPower, colors.hairline)
        }
        drawContent()
    }

    private fun DrawScope.drawFallbackLens(
        lens: LiquidLensSpec,
        alpha: Float,
        colors: nl.nanartravel.app.ui.design.NanarDesignColors,
    ) {
        val amt = lens.amount.coerceIn(0f, 1f)
        if (amt <= 0.001f) return
        val rect = lens.rect(size)
        if (rect.width <= 0f || rect.height <= 0f) return
        val radius = min(rect.width, rect.height) * 0.5f
        val corner = CornerRadius(radius, radius)
        val bubbleColor = when {
            colors.isDark && lens.lift > 0.3f -> Color.White.copy(alpha = 0.92f)
            else -> colors.lensFallback
        }
        drawRoundRect(
            color = bubbleColor,
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = corner,
            alpha = alpha * amt,
        )
        if (!colors.isDark || lens.lift <= 0.3f) {
            drawRoundRect(
                color = colors.hairline,
                topLeft = rect.topLeft,
                size = rect.size,
                cornerRadius = corner,
                alpha = alpha * amt,
                style = Stroke(width = 0.75.dp.toPx()),
            )
        }
    }

    private fun ContentDrawScope.resolveOutline(shape: Shape): Outline {
        val cached = cachedOutline
        if (cached != null && cachedShape == shape && cachedSize == size && cachedDir == layoutDirection &&
            cachedOutlineDensity == density
        ) {
            return cached
        }
        val fresh = shape.createOutline(size, layoutDirection, this)
        cachedOutline = fresh
        cachedShape = shape
        cachedSize = size
        cachedDir = layoutDirection
        cachedOutlineDensity = density
        outlinePath.rewind()
        outlinePath.addOutline(fresh)
        cachedRadii = extractCornerRadii(fresh, outlinePath, size)
        return fresh
    }

    private fun ContentDrawScope.drawBlurredDropShadow(
        shape: Shape,
        isDark: Boolean,
        cacheable: Boolean,
        alpha: Float,
    ) {
        val shadow = Shadow(
            radius = 14.dp,
            color = Color.Black.copy(alpha = if (isDark) 0.28f else 0.10f),
            offset = DpOffset(0.dp, 4.dp),
        )
        if (!cacheable) {
            with(DropShadowPainter(shape, shadow)) { draw(size, alpha = alpha) }
            return
        }
        val existing = blurredShadowPainter
        val painter = if (existing != null && blurredShadowShape == shape &&
            blurredShadowIsDark == isDark && blurredShadowDensity == density
        ) {
            existing
        } else {
            currentValueOf(LocalGraphicsContext).shadowContext.createDropShadowPainter(shape, shadow).also {
                blurredShadowPainter = it
                blurredShadowShape = shape
                blurredShadowIsDark = isDark
                blurredShadowDensity = density
            }
        }
        with(painter) { draw(size, alpha = alpha) }
    }

    private fun ContentDrawScope.drawLightDropShadow(
        shape: Shape,
        compact: Boolean,
        cacheable: Boolean,
        alpha: Float,
    ) {
        val shadowTint = Color(0xFF0A1224)
        if (!cacheable) {
            val transient = Shadow(
                radius = 18.dp,
                color = shadowTint.copy(alpha = 0.13f),
                offset = DpOffset(0.dp, 6.dp),
            )
            with(DropShadowPainter(shape, transient)) { draw(size, alpha = alpha) }
            return
        }
        val existing = ambientShadowPainter
        val (ambient, contact) = if (existing != null && dropShadowShape == shape &&
            dropShadowCompact == compact && dropShadowDensity == density
        ) {
            existing to contactShadowPainter
        } else {
            val ctx = currentValueOf(LocalGraphicsContext).shadowContext
            if (compact) {
                val p = ctx.createDropShadowPainter(
                    shape,
                    Shadow(radius = 5.dp, color = shadowTint.copy(alpha = 0.14f), offset = DpOffset(0.dp, 2.dp)),
                )
                p to null
            } else {
                val amb = ctx.createDropShadowPainter(
                    shape,
                    Shadow(radius = 18.dp, color = shadowTint.copy(alpha = 0.13f), offset = DpOffset(0.dp, 6.dp)),
                )
                val con = ctx.createDropShadowPainter(
                    shape,
                    Shadow(radius = 4.dp, color = shadowTint.copy(alpha = 0.07f), offset = DpOffset(0.dp, 1.5.dp)),
                )
                amb to con
            }.also { (amb, con) ->
                ambientShadowPainter = amb
                contactShadowPainter = con
                dropShadowShape = shape
                dropShadowCompact = compact
                dropShadowDensity = density
            }
        }
        with(ambient) { draw(size, alpha = alpha) }
        contact?.let { with(it) { draw(size, alpha = alpha) } }
    }

    private fun ContentDrawScope.drawInnerShadows(shape: Shape, isDark: Boolean, alpha: Float) {
        val existing = innerShadowPainter
        val (primary, topGloss) = if (existing != null && innerShadowShape == shape &&
            innerShadowIsDark == isDark && innerShadowDensity == density
        ) {
            existing to lightTopInnerPainter
        } else {
            val ctx = currentValueOf(LocalGraphicsContext).shadowContext
            if (isDark) {
                val darkInner = ctx.createInnerShadowPainter(
                    shape,
                    Shadow(radius = 8.dp, color = Color.White.copy(alpha = 0.16f), offset = DpOffset(0.dp, 1.dp)),
                )
                darkInner to null
            } else {
                val depth = ctx.createInnerShadowPainter(
                    shape,
                    Shadow(radius = 7.dp, color = Color(0xFF0F172A).copy(alpha = 0.09f), offset = DpOffset(0.dp, (-1.5).dp)),
                )
                val gloss = ctx.createInnerShadowPainter(
                    shape,
                    Shadow(radius = 5.dp, color = Color.White.copy(alpha = 0.72f), offset = DpOffset(0.dp, 1.5.dp)),
                )
                depth to gloss
            }.also { (p, t) ->
                innerShadowPainter = p
                lightTopInnerPainter = t
                innerShadowShape = shape
                innerShadowIsDark = isDark
                innerShadowDensity = density
            }
        }
        with(primary) { draw(size, alpha = alpha) }
        topGloss?.let { with(it) { draw(size, alpha = alpha) } }
    }

    private fun ContentDrawScope.originInSelf(sourceCoords: LayoutCoordinates, selfCoords: LayoutCoordinates): Offset {
        val centerInSource = sourceCoords.localPositionOf(selfCoords, Offset(size.width * 0.5f, size.height * 0.5f))
        return Offset(size.width * 0.5f - centerInSource.x, size.height * 0.5f - centerInSource.y)
    }

    private fun ContentDrawScope.prepareBackdropLayer(
        liquidState: LiquidState,
        intensity: GlassIntensity,
        lightDir: Offset,
        isDark: Boolean,
        allowBulge: Boolean,
        activeLens: LiquidLensSpec? = scope.lens,
    ): GraphicsLayer? {
        val selfCoords = requireLayoutCoordinates().takeIf { it.isAttached } ?: return null
        val primaryLayer = liquidState.layer
        val primaryCoords = liquidState.sourceCoordinates?.takeIf { it.isAttached }
        val primaryOrigin = if (primaryLayer != null && primaryCoords != null) originInSelf(primaryCoords, selfCoords) else null

        val secondaryState = scope.blendState?.takeIf { it !== liquidState && scope.blend < 0.999f }
        val secondaryLayer = secondaryState?.layer
        val secondaryCoords = secondaryState?.sourceCoordinates?.takeIf { it.isAttached }
        val secondaryOrigin = if (secondaryLayer != null && secondaryCoords != null) originInSelf(secondaryCoords, selfCoords) else null

        if (primaryOrigin == null && secondaryOrigin == null) return null

        val scaledFrost = scaleFrost(scope.frost, intensity)
        val scale = downsampleForFrost(scaledFrost)
        val blurPx = scaledFrost.toPx()
        var srcLeft = Float.POSITIVE_INFINITY
        var srcTop = Float.POSITIVE_INFINITY
        var srcRight = Float.NEGATIVE_INFINITY
        var srcBottom = Float.NEGATIVE_INFINITY
        if (primaryOrigin != null && primaryCoords != null) {
            srcLeft = min(srcLeft, primaryOrigin.x)
            srcTop = min(srcTop, primaryOrigin.y)
            srcRight = max(srcRight, primaryOrigin.x + primaryCoords.size.width)
            srcBottom = max(srcBottom, primaryOrigin.y + primaryCoords.size.height)
        }
        if (secondaryOrigin != null && secondaryCoords != null) {
            srcLeft = min(srcLeft, secondaryOrigin.x)
            srcTop = min(srcTop, secondaryOrigin.y)
            srcRight = max(srcRight, secondaryOrigin.x + secondaryCoords.size.width)
            srcBottom = max(srcBottom, secondaryOrigin.y + secondaryCoords.size.height)
        }
        val left = floor(max(-blurPx, srcLeft))
        val top = floor(max(-blurPx, srcTop))
        val right = ceil(min(size.width + blurPx, srcRight))
        val bottom = ceil(min(size.height + blurPx, srcBottom))
        if (right <= left || bottom <= top) return null

        val layer = backdropLayer ?: currentValueOf(LocalGraphicsContext).createGraphicsLayer().also { backdropLayer = it }
        layerScale = scale
        layerLeft = left
        layerTop = top
        applyEffect(layer, scale, blurPx * scale, left, top, intensity, lightDir, isDark, allowBulge, activeLens)

        val scaledW = max(1, ceil((right - left) * scale).toInt())
        val scaledH = max(1, ceil((bottom - top) * scale).toInt())
        layer.topLeft = IntOffset.Zero
        layer.record(size = IntSize(scaledW, scaledH)) {
            scale(scale, scale, Offset.Zero) {
                if (secondaryLayer != null && secondaryOrigin != null) {
                    translate(secondaryOrigin.x - left, secondaryOrigin.y - top) { drawLayer(secondaryLayer) }
                }
                if (primaryLayer != null && primaryOrigin != null) {
                    val b = scope.blend.coerceIn(0f, 1f)
                    if (secondaryLayer != null && secondaryOrigin != null && b < 0.999f) {
                        if (b > 0.001f) {
                            blendPaint.alpha = b
                            drawContext.canvas.saveLayer(Rect(0f, 0f, right - left, bottom - top), blendPaint)
                            translate(primaryOrigin.x - left, primaryOrigin.y - top) { drawLayer(primaryLayer) }
                            drawContext.canvas.restore()
                        }
                    } else {
                        translate(primaryOrigin.x - left, primaryOrigin.y - top) { drawLayer(primaryLayer) }
                    }
                }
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
        isDark: Boolean,
        allowBulge: Boolean,
        lens: LiquidLensSpec? = scope.lens,
    ) {
        val x0 = -left * s
        val y0 = -top * s
        val x1 = x0 + size.width * s
        val y1 = y0 + size.height * s
        val refraction = scaleRefraction(scope.refraction, intensity)
        val pressState = scope.press
        val activePress = if (allowBulge && pressState != null && pressState.isActive) pressState else null
        val pressAmt = activePress?.strength?.value ?: 0f
        val hasPress = activePress != null && pressAmt > 0.001f
        val px = if (hasPress) x0 + activePress.x.floatValue * s else 0f
        val py = if (hasPress) y0 + activePress.y.floatValue * s else 0f
        val debug = if (scope.debugRim) 1f else 0f

        val rawLensRect = lens?.rect(size)?.takeIf { it.width > 0f && it.height > 0f }
        val activeLens = if (lens != null && rawLensRect != null && lens.amount > 0.001f) lens else null
        val lensAmt = activeLens?.amount?.coerceIn(0f, 1f) ?: 0f
        val lensLift = activeLens?.lift ?: 0f
        val lx0 = if (activeLens != null && rawLensRect != null) x0 + rawLensRect.left * s else 0f
        val ly0 = if (activeLens != null && rawLensRect != null) y0 + rawLensRect.top * s else 0f
        val lx1 = if (activeLens != null && rawLensRect != null) x0 + rawLensRect.right * s else 0f
        val ly1 = if (activeLens != null && rawLensRect != null) y0 + rawLensRect.bottom * s else 0f
        val lumaRange = scope.lumaRange
        val barTint = if (lensAmt > 0.001f) scaleTint(scope.tint, intensity) else Color.Transparent

        pendingKey[0] = scaledBlurPx
        pendingKey[1] = refraction
        pendingKey[2] = scope.curve
        pendingKey[3] = scope.dispersion
        pendingKey[4] = scope.saturation
        pendingKey[5] = scope.edge
        pendingKey[6] = x0
        pendingKey[7] = y0
        pendingKey[8] = x1
        pendingKey[9] = y1
        pendingKey[10] = cachedRadii[0] * s
        pendingKey[11] = cachedRadii[1] * s
        pendingKey[12] = cachedRadii[2] * s
        pendingKey[13] = cachedRadii[3] * s
        pendingKey[14] = lightDir.x
        pendingKey[15] = lightDir.y
        pendingKey[16] = px
        pendingKey[17] = py
        pendingKey[18] = pressAmt + debug * 100f
        pendingKey[19] = lx0
        pendingKey[20] = ly0
        pendingKey[21] = lx1
        pendingKey[22] = ly1
        pendingKey[23] = lensAmt
        pendingKey[24] = lensLift
        pendingKey[25] = lumaRange.start
        pendingKey[26] = lumaRange.endInclusive
        pendingKey[27] = barTint.red
        pendingKey[28] = barTint.green
        pendingKey[29] = barTint.blue
        pendingKey[30] = barTint.alpha
        pendingKey[31] = if (isDark) 0f else 1f
        if (pendingKey.contentEquals(effectKey)) return
        pendingKey.copyInto(effectKey)

        rectArray[0] = x0; rectArray[1] = y0; rectArray[2] = x1; rectArray[3] = y1
        radiiArray[0] = pendingKey[10]; radiiArray[1] = pendingKey[11]
        radiiArray[2] = pendingKey[12]; radiiArray[3] = pendingKey[13]
        lensRectArray[0] = lx0; lensRectArray[1] = ly0; lensRectArray[2] = lx1; lensRectArray[3] = ly1
        val blur = if (scaledBlurPx >= 0.5f) {
            if (cachedBlurEffect == null || cachedBlurPx != scaledBlurPx) {
                cachedBlurPx = scaledBlurPx
                cachedBlurEffect = android.graphics.RenderEffect.createBlurEffect(
                    scaledBlurPx,
                    scaledBlurPx,
                    android.graphics.Shader.TileMode.CLAMP,
                )
            }
            cachedBlurEffect
        } else {
            cachedBlurPx = Float.NaN
            cachedBlurEffect = null
            null
        }
        layer.renderEffect = LiquidShader.createEffect(
            rect = rectArray,
            radii = radiiArray,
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
            lensRect = lensRectArray,
            lensAmt = lensAmt,
            lensLift = lensLift,
            lumaRange = lumaRange,
            barTint = barTint,
            isDark = isDark,
        ).asComposeRenderEffect()
    }

    private companion object {
        val DefaultLightDir = Offset(0.7071f, 0.7071f)
    }
}
