package nl.nanartravel.app.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarRadii
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.liquid.rememberLiquidPressState
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.rememberQuantizedBlurPool
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.motion.springFrameRate
import nl.nanartravel.app.ui.motion.tactile

/**
 * Floating bottom interaction dock (`Dock` glass material) that morphs on a single progress value
 * (`0f` expanded card -> `1f` compact pill) using [NanarSprings.fluidMorph] and reports its root
 * bounds via [onBoundsChanged] so sheets grow out of the dock. [morphProgressOverride] freezes
 * the morph at a fixed `0f..1f` value for previews.
 */
@Composable
fun LiquidDock(
    collapsed: Boolean,
    onExpand: () -> Unit,
    liquidState: LiquidState?,
    modifier: Modifier = Modifier,
    onBoundsChanged: (Rect) -> Unit = {},
    morphProgressOverride: Float? = null,
    compactContent: @Composable BoxScope.() -> Unit,
    expandedContent: @Composable BoxScope.() -> Unit,
) {
    val colors = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val ls = currentLiquidStrings
    val snap = shouldSnapMotion()
    val density = LocalDensity.current
    val sheetRadiusPx = with(density) { (if (isBlurred) 24.dp else NanarRadii.Sheet).toPx() }
    val minHeightPx = with(density) { 48.dp.roundToPx() }
    val animatedProgressState = animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = if (collapsed) NanarSprings.liquidBubbleClose(designStyle, snap) else NanarSprings.fluidMorph(designStyle, snap),
        label = "liquidDockMorph",
    )
    val overrideState = rememberUpdatedState(morphProgressOverride)
    val progress: () -> Float = remember(animatedProgressState, overrideState) {
        { overrideState.value ?: animatedProgressState.value }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = rememberLiquidPressState()

    val measurePolicy = remember(minHeightPx, progress) {
        MeasurePolicy { measurables, constraints ->
            val p = progress()
            val expMinWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
            if (p <= 0.001f) {
                val expPlaceable = measurables.first { it.layoutId == EXPANDED_SLOT }
                    .measure(constraints.copy(minWidth = expMinWidth, minHeight = 0))
                val width = constraints.constrainWidth(expPlaceable.width)
                val height = constraints.constrainHeight(expPlaceable.height.coerceAtLeast(minHeightPx))
                return@MeasurePolicy layout(width, height) {
                    expPlaceable.placeRelative((width - expPlaceable.width) / 2, 0)
                }
            }
            if (p >= 0.999f) {
                val cmpPlaceable = measurables.first { it.layoutId == COMPACT_SLOT }
                    .measure(constraints.copy(minWidth = 0, minHeight = 0))
                val width = constraints.constrainWidth(cmpPlaceable.width)
                val height = constraints.constrainHeight(cmpPlaceable.height.coerceAtLeast(minHeightPx))
                return@MeasurePolicy layout(width, height) {
                    cmpPlaceable.placeRelative(
                        (width - cmpPlaceable.width) / 2,
                        (height - cmpPlaceable.height) / 2,
                    )
                }
            }
            val expPlaceable = measurables.first { it.layoutId == EXPANDED_SLOT }
                .measure(constraints.copy(minWidth = expMinWidth, minHeight = 0))
            val cmpPlaceable = measurables.first { it.layoutId == COMPACT_SLOT }
                .measure(constraints.copy(minWidth = 0, minHeight = 0))
            val width = constraints.constrainWidth(
                lerp(expPlaceable.width.toFloat(), cmpPlaceable.width.toFloat(), p).roundToInt(),
            )
            val height = constraints.constrainHeight(
                lerp(expPlaceable.height.toFloat(), cmpPlaceable.height.toFloat(), p)
                    .roundToInt()
                    .coerceAtLeast(minHeightPx),
            )
            layout(width, height) {
                // Smooth overlapping optical cross-dissolve with zero blank glass gap mid-flight.
                if (p < 0.50f) {
                    expPlaceable.placeRelative((width - expPlaceable.width) / 2, 0)
                }
                if (p > 0.36f) {
                    cmpPlaceable.placeRelative(
                        (width - cmpPlaceable.width) / 2,
                        (height - cmpPlaceable.height) / 2,
                    )
                }
            }
        }
    }

    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val bloomBrush = remember(colors.isDark) {
        val peak = if (colors.isDark) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.88f)
        Brush.linearGradient(0f to peak, 0.5f to peak.copy(alpha = 0.16f), 1f to peak.copy(alpha = 0.45f))
    }
    val bloomStroke = remember(density) { Stroke(with(density) { 1.75.dp.toPx() }) }
    val expandedShape = remember(sheetRadiusPx) { DockMorphShape(sheetRadiusPx, 0f) }
    val compactShape = remember(sheetRadiusPx) { DockMorphShape(sheetRadiusPx, 1f) }
    val morphShapes = remember(sheetRadiusPx, expandedShape, compactShape) {
        MorphShapeHolder(sheetRadiusPx, expandedShape, compactShape)
    }
    val isMorphing by remember(animatedProgressState) {
        derivedStateOf { animatedProgressState.value > 0.001f && animatedProgressState.value < 0.999f }
    }
    val dockMod = modifier
        .springFrameRate(!snap && isMorphing)
        .onPlaced { onBoundsChanged(it.boundsInRoot()) }
        .tactile(interactionSource, TactileSize.Control, liquidPress = pressState)
        .liquid(liquidState) {
            val p = progress()
            material(LiquidMaterial.Dock)
            shape = morphShapes.forProgress(p)
            tint = colors.dockTint
            if (!colors.isDark) lumaRange = 0.55f..1.0f
            fallbackTint = colors.dockFallback
            edge = LiquidMaterial.Dock.edge
            val settled = p <= 0.001f || p >= 0.999f
            innerShadow = settled
            cacheShadow = settled
            press = if (p > 0.5f || pressState.isActive) pressState else null
        }
        .graphicsLayer {
            clip = true
            shape = morphShapes.forProgress(progress())
        }
        .drawWithContent {
            drawContent()
            if (!snap && !lowPower && !isBlurred) {
                val clamped = progress().coerceIn(0f, 1f)
                val bloom = sin(clamped * PI).toFloat()
                if (bloom > 0.01f) {
                    val maxR = size.height * 0.5f
                    val r = lerp(sheetRadiusPx, maxR, clamped).coerceIn(0f, maxR)
                    drawRoundRect(
                        brush = bloomBrush,
                        cornerRadius = CornerRadius(r),
                        alpha = bloom * if (colors.isDark) 0.42f else 0.52f,
                        style = bloomStroke,
                    )
                }
            }
        }

    Layout(
        modifier = dockMod,
        measurePolicy = measurePolicy,
        content = {
            CompositionLocalProvider(LocalInsideLiquidGlass provides true) {
                ExpandedDockSlot(progress = progress, snap = snap, lowPower = lowPower, isBlurred = isBlurred, content = expandedContent)
                CompactDockSlot(
                    progress = progress,
                    snap = snap,
                    lowPower = lowPower,
                    isBlurred = isBlurred,
                    interactionSource = interactionSource,
                    expandLabel = ls.dockExpand,
                    onExpand = onExpand,
                    content = compactContent,
                )
            }
        },
    )
}

@Composable
private fun ExpandedDockSlot(
    progress: () -> Float,
    snap: Boolean,
    lowPower: Boolean,
    isBlurred: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val blurPool = rememberQuantizedBlurPool(4f)
    val isExpandedInteractive by remember(progress) { derivedStateOf { progress() < 0.42f } }
    Box(
        modifier = Modifier
            .layoutId(EXPANDED_SLOT)
            .fillMaxWidth()
            .graphicsLayer {
                val p = progress()
                val vis = (1f - p / 0.50f).coerceIn(0f, 1f)
                val s = when {
                    snap || vis >= 1f -> 1f
                    isBlurred -> 0.97f + 0.03f * vis
                    else -> 0.94f + 0.06f * vis
                }
                alpha = vis
                scaleX = s
                scaleY = s
                translationY = if (!snap && !isBlurred && vis < 1f) (1f - vis) * 6.dp.toPx() else 0f
                renderEffect = if (!snap && !lowPower && !isBlurred && vis < 0.92f) {
                    blurPool.effectFor((1f - vis) * 4f, density)
                } else {
                    null
                }
            }
            .then(if (isExpandedInteractive) Modifier else Modifier.clearAndSetSemantics {})
            .padding(14.dp),
        content = content,
    )
}

@Composable
private fun CompactDockSlot(
    progress: () -> Float,
    snap: Boolean,
    lowPower: Boolean,
    isBlurred: Boolean,
    interactionSource: MutableInteractionSource,
    expandLabel: String,
    onExpand: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val blurPool = rememberQuantizedBlurPool(4f)
    val isCompactInteractive by remember(progress) { derivedStateOf { progress() > 0.52f } }
    Box(
        modifier = Modifier
            .layoutId(COMPACT_SLOT)
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                val vis = ((progress() - 0.36f) / 0.64f).coerceIn(0f, 1f)
                val s = when {
                    snap || vis >= 1f -> 1f
                    isBlurred -> 0.97f + 0.03f * vis
                    else -> 0.90f + 0.10f * vis
                }
                alpha = vis
                scaleX = s
                scaleY = s
                renderEffect = if (!snap && !lowPower && !isBlurred && vis < 0.92f) {
                    blurPool.effectFor((1f - vis) * 4f, density)
                } else {
                    null
                }
            }
            .then(
                if (isCompactInteractive) {
                    Modifier
                        .semantics { contentDescription = expandLabel }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = onExpand,
                        )
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

private const val EXPANDED_SLOT = "expanded"
private const val COMPACT_SLOT = "compact"

private class DockMorphShape(
    private val sheetRadiusPx: Float,
    private val progress: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val maxR = size.height * 0.5f
        val r = lerp(sheetRadiusPx, maxR, progress).coerceIn(0f, maxR)
        return Outline.Rounded(RoundRect(Rect(Offset.Zero, size), CornerRadius(r)))
    }

    override fun equals(other: Any?): Boolean =
        other is DockMorphShape && other.sheetRadiusPx == sheetRadiusPx && other.progress == progress

    override fun hashCode(): Int = 31 * sheetRadiusPx.hashCode() + progress.hashCode()
}

private class MorphShapeHolder(
    private val sheetRadiusPx: Float,
    private val expanded: DockMorphShape,
    private val compact: DockMorphShape,
) {
    private var lastP = Float.NaN
    private var lastShape: DockMorphShape? = null

    fun forProgress(p: Float): DockMorphShape {
        if (p <= 0.001f) return expanded
        if (p >= 0.999f) return compact
        val q = (p.coerceIn(0f, 1f) * 32f).roundToInt() / 32f
        val cached = lastShape
        if (q == lastP && cached != null) return cached
        return DockMorphShape(sheetRadiusPx, q).also {
            lastP = q
            lastShape = it
        }
    }
}
