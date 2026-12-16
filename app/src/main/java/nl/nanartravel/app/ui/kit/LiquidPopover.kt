package nl.nanartravel.app.ui.kit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp as lerpFloat
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarRadii
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.blurredGlassBorderBrush
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.rememberQuantizedBlurPool
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.motion.springFrameRate

private class PopoverAnchorCache {
    var lastAnchor: Rect? = null
}

private class PopoverLayoutCache {
    var targetRect: Rect = Rect.Zero
    var unionRect: Rect = Rect.Zero
}

private data class PopoverDropletClipShape(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val radiusPx: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = (right - left).coerceAtLeast(1f)
        val h = (bottom - top).coerceAtLeast(1f)
        val r = radiusPx.coerceIn(0f, minOf(w, h) * 0.5f)
        return Outline.Rounded(RoundRect(left, top, left + w, top + h, CornerRadius(r)))
    }
}

private class PopoverClipShapeCache {
    private var lastL = Float.NaN
    private var lastT = Float.NaN
    private var lastR = Float.NaN
    private var lastB = Float.NaN
    private var lastRadius = Float.NaN
    private var lastShape: PopoverDropletClipShape? = null

    fun forRect(rect: Rect, radiusPx: Float): PopoverDropletClipShape {
        val l = (rect.left * 2f).roundToInt() * 0.5f
        val t = (rect.top * 2f).roundToInt() * 0.5f
        val r = (rect.right * 2f).roundToInt() * 0.5f
        val b = (rect.bottom * 2f).roundToInt() * 0.5f
        val rad = (radiusPx * 2f).roundToInt() * 0.5f
        val cached = lastShape
        if (cached != null && lastL == l && lastT == t && lastR == r && lastB == b && lastRadius == rad) {
            return cached
        }
        return PopoverDropletClipShape(l, t, r, b, rad).also {
            lastL = l; lastT = t; lastR = r; lastB = b; lastRadius = rad
            lastShape = it
        }
    }
}

/**
 * Shared draw-phase morph progress holder between a trigger bar (e.g. [ControlCapsule]) and its
 * [LiquidPopover], allowing the source bar to yield its glass surface cleanly with zero recomposition.
 */
@Stable
class LiquidPopoverHostState {
    internal val progress = Animatable(0f, visibilityThreshold = POPOVER_VISIBILITY_THRESHOLD)

    /** Current morph progress `0f..1f+` (read inside draw/graphicsLayer for zero recompositions). */
    val morphProgress: Float
        get() = progress.value

    /** True while the popover owns the morphing liquid surface so the resting trigger hides cleanly. */
    val ownsSource: Boolean
        get() = progress.value > 0.001f
}

private const val POPOVER_VISIBILITY_THRESHOLD = 0.001f

@Composable
fun rememberLiquidPopoverHostState(): LiquidPopoverHostState = remember { LiquidPopoverHostState() }

/**
 * Apple iOS 26.2 RC-style anchored liquid glass popover that morphs on GPU straight out of
 * [anchorBounds] (in root window coordinates, e.g. from [BoundsCapture.boundsInRoot]) into a
 * frosted [LiquidMaterial.Panel] card and collapses smoothly back into the anchor on dismiss.
 *
 * When [sourceHandoff] is true (with [hostState] & optional [sourceContent]), the source bar itself
 * becomes the popover bubble — preventing a bubble from spawning out of another bubble.
 */
@Composable
fun LiquidPopover(
    visible: Boolean,
    anchorBounds: Rect?,
    onDismissRequest: () -> Unit,
    liquidState: LiquidState?,
    modifier: Modifier = Modifier,
    placement: LiquidPopoverPlacement = LiquidPopoverPlacement.Auto,
    anchorGap: Dp = 10.dp,
    horizontalMargin: Dp = 12.dp,
    maxWidth: Dp = Dp.Unspecified,
    cornerRadius: Dp = NanarRadii.Card,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    tint: Color = Color.Unspecified,
    fallbackTint: Color = Color.Unspecified,
    sourceTint: Color = Color.Unspecified,
    sourceFallbackTint: Color = Color.Unspecified,
    scrimAlphaScale: Float = 0.45f,
    paneTitle: String? = null,
    sourceHandoff: Boolean = false,
    hostState: LiquidPopoverHostState? = null,
    sourceContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val inspection = LocalInspectionMode.current
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val snap = shouldSnapMotion() || inspection
    val resolvedCornerRadius = if (isBlurred && cornerRadius == NanarRadii.Card) 20.dp else cornerRadius
    val anchorCache = remember { PopoverAnchorCache() }
    if (anchorBounds != null && !anchorBounds.isEmpty) {
        anchorCache.lastAnchor = anchorBounds
    }
    val progress = hostState?.progress ?: remember {
        Animatable(if (visible && snap) 1f else 0f, visibilityThreshold = POPOVER_VISIBILITY_THRESHOLD)
    }

    LaunchedEffect(visible, snap, designStyle) {
        val target = if (visible) 1f else 0f
        if (snap) {
            progress.snapTo(target)
        } else {
            val spec = if (visible) NanarSprings.liquidBubble<Float>(designStyle) else NanarSprings.liquidBubbleClose(designStyle)
            progress.animateTo(target, spec)
        }
    }

    val shouldCompose by remember(visible, progress) {
        derivedStateOf { visible || progress.value > 0.001f }
    }
    if (!shouldCompose) return

    if (visible) {
        BackHandler(onBack = onDismissRequest)
    }

    val colors = NanarDesign.colors
    var containerOrigin by remember { mutableStateOf(Offset.Zero) }
    val resolvedTint = if (tint != Color.Unspecified) tint else colors.sheetTint(0.5f)
    val resolvedFallback = if (fallbackTint != Color.Unspecified) fallbackTint else colors.sheetFallback

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onPlaced { coords ->
                val pos = coords.positionInRoot()
                if (containerOrigin != pos) containerOrigin = pos
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) * scrimAlphaScale }
                .background(colors.scrim)
                .then(
                    if (visible) {
                        Modifier.pointerInput(onDismissRequest) { detectTapGestures { onDismissRequest() } }
                    } else {
                        Modifier
                    },
                ),
        )
        LiquidPopoverBubble(
            visible = visible,
            progress = progress,
            anchorInRoot = anchorCache.lastAnchor,
            containerOrigin = containerOrigin,
            containerWidthPx = constraints.maxWidth.toFloat(),
            containerHeightPx = constraints.maxHeight.toFloat(),
            placement = placement,
            anchorGap = anchorGap,
            horizontalMargin = horizontalMargin,
            maxWidth = maxWidth,
            cornerRadius = resolvedCornerRadius,
            contentPadding = contentPadding,
            liquidState = liquidState,
            tint = resolvedTint,
            fallbackTint = resolvedFallback,
            sourceTint = sourceTint,
            sourceFallbackTint = sourceFallbackTint,
            isDark = colors.isDark,
            isBlurred = isBlurred,
            hairlineColor = colors.hairline,
            lowPower = lowPower,
            snap = snap,
            inspection = inspection,
            paneTitle = paneTitle,
            sourceHandoff = sourceHandoff,
            sourceContent = sourceContent,
            onDismissRequest = onDismissRequest,
            content = content,
        )
    }
}

@Composable
private fun LiquidPopoverBubble(
    visible: Boolean,
    progress: Animatable<Float, *>,
    anchorInRoot: Rect?,
    containerOrigin: Offset,
    containerWidthPx: Float,
    containerHeightPx: Float,
    placement: LiquidPopoverPlacement,
    anchorGap: Dp,
    horizontalMargin: Dp,
    maxWidth: Dp,
    cornerRadius: Dp,
    contentPadding: PaddingValues,
    liquidState: LiquidState?,
    tint: Color,
    fallbackTint: Color,
    sourceTint: Color,
    sourceFallbackTint: Color,
    isDark: Boolean,
    isBlurred: Boolean,
    hairlineColor: Color,
    lowPower: Boolean,
    snap: Boolean,
    inspection: Boolean,
    paneTitle: String?,
    sourceHandoff: Boolean,
    sourceContent: (@Composable () -> Unit)?,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val safeArea = WindowInsets.safeDrawing.asPaddingValues()
    val marginPx = with(density) { horizontalMargin.toPx() }
    val gapPx = with(density) { anchorGap.toPx() }
    val radiusPx = with(density) { cornerRadius.toPx() }
    val overshootPadPx = with(density) { 18.dp.toPx() }
    val topInsetPx = with(density) { safeArea.calculateTopPadding().toPx() + 8.dp.toPx() }
    val bottomInsetPx = with(density) { safeArea.calculateBottomPadding().toPx() + 8.dp.toPx() }
    val maxWidthPx = if (maxWidth != Dp.Unspecified) with(density) { maxWidth.toPx() } else Float.POSITIVE_INFINITY
    val localAnchor = anchorInRoot?.translate(-containerOrigin)
    val layoutCache = remember { PopoverLayoutCache() }
    val clipShapeCache = remember { PopoverClipShapeCache() }
    val blurPool = rememberQuantizedBlurPool(LiquidPopoverMath.OPEN_MAX_BLUR_DP)
    val sourceBlurPool = rememberQuantizedBlurPool(5f)
    val hasSourceGhost = sourceHandoff && sourceContent != null && localAnchor != null && !localAnchor.isEmpty
    val rimBrush = remember(isDark) {
        val peak = if (isDark) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.94f)
        val mid = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.34f)
        Brush.linearGradient(0f to peak, 0.42f to mid, 1f to peak.copy(alpha = peak.alpha * 0.55f))
    }
    val restStroke = remember(density) { Stroke(with(density) { 1.5.dp.toPx() }) }
    val lightCoolBrush = remember {
        val ink = Color(0xFF0A1224)
        Brush.linearGradient(
            0f to ink.copy(alpha = 0.09f),
            0.42f to ink.copy(alpha = 0.06f),
            0.72f to ink.copy(alpha = 0.13f),
            1f to ink.copy(alpha = 0.19f),
        )
    }
    val topGlossColor = remember(isDark) { Color.White.copy(alpha = if (isDark) 0.10f else 0.42f) }
    val bloomStroke = remember(density) { Stroke(with(density) { 2.2.dp.toPx() }) }
    val lowPowerStroke = remember(density) { Stroke(with(density) { 1.dp.toPx() }) }
    val blurredRimBrush = remember(isDark) { blurredGlassBorderBrush(isDark) }

    Layout(
        modifier = Modifier
            .offset {
                IntOffset(layoutCache.unionRect.left.roundToInt(), layoutCache.unionRect.top.roundToInt())
            }
            .springFrameRate(!snap && progress.isRunning)
            .then(
                if (!isDark && !lowPower && !inspection && !isBlurred) {
                    Modifier.drawBehind {
                        val p = progress.value
                        val target = layoutCache.targetRect
                        if (p <= 0.001f || target.isEmpty) return@drawBehind
                        val frame = LiquidPopoverMath.computeFrame(p, localAnchor, target, radiusPx, closing = !visible, sourceHandoff = sourceHandoff)
                        val localRect = frame.rect.translate(-layoutCache.unionRect.topLeft)
                        val elev = (0.55f + 0.45f * p.coerceIn(0f, 1f)) * frame.surfaceAlpha
                        if (elev > 0.005f) drawLightMorphShadow(localRect, frame.cornerRadiusPx, elev)
                    }
                } else {
                    Modifier
                },
            )
            .graphicsLayer {
                val p = progress.value
                val target = layoutCache.targetRect
                if (p <= 0.001f || target.isEmpty) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val frame = LiquidPopoverMath.computeFrame(p, localAnchor, target, radiusPx, closing = !visible, sourceHandoff = sourceHandoff)
                val localRect = frame.rect.translate(-layoutCache.unionRect.topLeft)
                clip = true
                shape = clipShapeCache.forRect(localRect, frame.cornerRadiusPx)
                alpha = frame.surfaceAlpha
            }
            .drawWithContent {
                drawContent()
                val p = progress.value
                val target = layoutCache.targetRect
                if (p <= 0.001f || target.isEmpty) return@drawWithContent
                val frame = LiquidPopoverMath.computeFrame(p, localAnchor, target, radiusPx, closing = !visible, sourceHandoff = sourceHandoff)
                val localRect = frame.rect.translate(-layoutCache.unionRect.topLeft)
                val cr = CornerRadius(frame.cornerRadiusPx)
                if (isBlurred) {
                    drawRoundRect(
                        brush = blurredRimBrush,
                        topLeft = localRect.topLeft,
                        size = localRect.size,
                        cornerRadius = cr,
                        alpha = frame.surfaceAlpha,
                        style = lowPowerStroke,
                    )
                } else if (lowPower) {
                    drawRoundRect(
                        color = hairlineColor,
                        topLeft = localRect.topLeft,
                        size = localRect.size,
                        cornerRadius = cr,
                        alpha = frame.surfaceAlpha,
                        style = lowPowerStroke,
                    )
                } else {
                    val glossH = minOf(localRect.height, 6.dp.toPx())
                    if (glossH > 1f && frame.surfaceAlpha > 0.01f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(topGlossColor.copy(alpha = topGlossColor.alpha * frame.surfaceAlpha), Color.Transparent),
                                startY = localRect.top,
                                endY = localRect.top + glossH,
                            ),
                            topLeft = localRect.topLeft,
                            size = Size(localRect.width, glossH),
                        )
                    }
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = localRect.topLeft,
                        size = localRect.size,
                        cornerRadius = cr,
                        alpha = frame.surfaceAlpha * if (isDark) 0.42f else 0.78f,
                        style = restStroke,
                    )
                    if (!isDark) {
                        drawRoundRect(
                            brush = lightCoolBrush,
                            topLeft = localRect.topLeft,
                            size = localRect.size,
                            cornerRadius = cr,
                            alpha = frame.surfaceAlpha,
                            style = lowPowerStroke,
                        )
                    }
                    if (!snap && frame.edgeBloom > 0.01f) {
                        drawRoundRect(
                            brush = rimBrush,
                            topLeft = localRect.topLeft,
                            size = localRect.size,
                            cornerRadius = cr,
                            alpha = frame.edgeBloom * if (isDark) 0.58f else 0.65f,
                            style = bloomStroke,
                        )
                    }
                }
            },
        content = {
            Box(
                modifier = Modifier.liquid(liquidState) {
                    material(LiquidMaterial.Panel)
                    shape = RectangleShape
                    val blend = (progress.value / 0.28f).coerceIn(0f, 1f)
                    this.tint = if (!snap && sourceTint != Color.Unspecified && blend < 0.999f) {
                        lerp(sourceTint, tint, blend)
                    } else {
                        tint
                    }
                    this.fallbackTint = if (!snap && sourceFallbackTint != Color.Unspecified && blend < 0.999f) {
                        lerp(sourceFallbackTint, fallbackTint, blend)
                    } else {
                        fallbackTint
                    }
                    edge = 0f
                    rimAlpha = 0f
                    innerShadow = false
                    dropShadow = false
                },
            )
            CompositionLocalProvider(
                LocalInsideLiquidGlass provides true,
                LocalLiquidInteractive provides visible,
            ) {
                Column(
                    modifier = Modifier
                        .then(if (maxWidth == Dp.Unspecified) Modifier.fillMaxWidth() else Modifier)
                        .graphicsLayer {
                            val p = progress.value
                            val target = layoutCache.targetRect
                            if (p <= 0.001f || target.isEmpty) {
                                alpha = 0f
                                renderEffect = null
                                return@graphicsLayer
                            }
                            val frame = LiquidPopoverMath.computeFrame(
                                progress = p,
                                anchorLocal = localAnchor,
                                targetRect = target,
                                targetCornerRadiusPx = radiusPx,
                                closing = !visible,
                                sourceHandoff = sourceHandoff,
                            )
                            alpha = frame.contentAlpha
                            scaleX = frame.contentScale
                            scaleY = frame.contentScale
                            translationX = frame.contentOffsetX
                            translationY = frame.contentOffsetY
                            transformOrigin = TransformOrigin(frame.pivotFractionX, frame.pivotFractionY)
                            renderEffect = if (!snap && !lowPower && !inspection && !isBlurred) {
                                blurPool.effectFor(frame.contentBlurDp, this.density)
                            } else {
                                null
                            }
                        }
                        .then(
                            if (visible) {
                                Modifier
                                    .sheetSemantics(paneTitle, onDismissRequest)
                                    .pointerInput(Unit) { detectTapGestures { } }
                            } else {
                                Modifier
                            },
                        )
                        .padding(contentPadding),
                    content = content,
                )
            }
            val anchor = localAnchor
            val renderSource = sourceContent
            if (hasSourceGhost && anchor != null && renderSource != null) {
                CompositionLocalProvider(LocalLiquidInteractive provides false) {
                    Box(
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                        modifier = Modifier.graphicsLayer {
                            val p = progress.value
                            val target = layoutCache.targetRect
                            if (p <= 0.001f || target.isEmpty) {
                                alpha = 0f
                                renderEffect = null
                                return@graphicsLayer
                            }
                            val frame = LiquidPopoverMath.computeFrame(
                                progress = p,
                                anchorLocal = anchor,
                                targetRect = target,
                                targetCornerRadiusPx = radiusPx,
                                closing = !visible,
                                sourceHandoff = true,
                            )
                            alpha = frame.sourceContentAlpha
                            scaleX = frame.sourceContentScale
                            scaleY = frame.sourceContentScale
                            transformOrigin = TransformOrigin(frame.pivotFractionX, frame.pivotFractionY)
                            translationX = lerpFloat(frame.rect.left - anchor.left, frame.rect.right - anchor.right, frame.pivotFractionX)
                            translationY = lerpFloat(frame.rect.top - anchor.top, frame.rect.bottom - anchor.bottom, frame.pivotFractionY)
                            renderEffect = if (!snap && !lowPower && !inspection && !isBlurred) {
                                sourceBlurPool.effectFor(frame.sourceContentBlurDp, this.density)
                            } else {
                                null
                            }
                        },
                    ) { renderSource() }
                }
            }
        },
    ) { measurables, constraints ->
        val availW = (containerWidthPx - marginPx * 2f).coerceAtLeast(1f)
        val targetMaxW = minOf(availW, maxWidthPx).roundToInt().coerceAtLeast(1)
        val targetMinW = if (maxWidth == Dp.Unspecified) targetMaxW else 0
        val availH = (containerHeightPx - topInsetPx - bottomInsetPx).roundToInt().coerceAtLeast(1)
        val contentPlaceable = measurables[1].measure(
            constraints.copy(minWidth = targetMinW, maxWidth = targetMaxW, minHeight = 0, maxHeight = availH),
        )
        val targetRect = LiquidPopoverMath.resolveTargetRect(
            containerSize = Size(containerWidthPx, containerHeightPx),
            contentSize = Size(contentPlaceable.width.toFloat(), contentPlaceable.height.toFloat()),
            anchorLocal = localAnchor,
            placement = placement,
            gapPx = gapPx,
            marginPx = marginPx,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
        )
        val rawUnion = LiquidPopoverMath.unionBounds(targetRect, localAnchor, overshootPadPx)
        val unionRect = Rect(
            left = rawUnion.left.coerceIn(0f, containerWidthPx),
            top = rawUnion.top.coerceIn(0f, containerHeightPx),
            right = rawUnion.right.coerceIn(0f, containerWidthPx),
            bottom = rawUnion.bottom.coerceIn(0f, containerHeightPx),
        )
        layoutCache.targetRect = targetRect
        layoutCache.unionRect = unionRect
        val unionW = unionRect.width.roundToInt().coerceAtLeast(1)
        val unionH = unionRect.height.roundToInt().coerceAtLeast(1)
        val glassPlaceable = measurables[0].measure(Constraints.fixed(unionW, unionH))
        val sourcePlaceable = if (measurables.size > 2 && localAnchor != null && !localAnchor.isEmpty) {
            val aw = localAnchor.width.roundToInt().coerceAtLeast(1)
            val ah = localAnchor.height.roundToInt().coerceAtLeast(1)
            measurables[2].measure(Constraints.fixed(aw, ah))
        } else {
            null
        }
        layout(unionW, unionH) {
            glassPlaceable.placeRelative(0, 0)
            contentPlaceable.placeRelative(
                (targetRect.left - unionRect.left).roundToInt(),
                (targetRect.top - unionRect.top).roundToInt(),
            )
            if (sourcePlaceable != null && localAnchor != null) {
                sourcePlaceable.placeRelative(
                    (localAnchor.left - unionRect.left).roundToInt(),
                    (localAnchor.top - unionRect.top).roundToInt(),
                )
            }
        }
    }
}
