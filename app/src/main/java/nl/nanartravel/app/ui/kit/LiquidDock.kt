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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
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
import kotlin.math.roundToInt
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarRadii
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.liquid.rememberLiquidPressState
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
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
    val ls = currentLiquidStrings
    val reducedMotion = NanarDesign.reducedMotion
    val density = LocalDensity.current
    val sheetRadiusPx = with(density) { NanarRadii.Sheet.toPx() }
    val minHeightPx = with(density) { 48.dp.roundToPx() }
    val animatedProgressState = animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = NanarSprings.fluidMorph(reducedMotion),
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
                // Skip placing hidden branch so it draws nothing and takes zero pointer input.
                if (p < 0.4f) {
                    expPlaceable.placeRelative((width - expPlaceable.width) / 2, 0)
                }
                if (p > 0.5f) {
                    cmpPlaceable.placeRelative(
                        (width - cmpPlaceable.width) / 2,
                        (height - cmpPlaceable.height) / 2,
                    )
                }
            }
        }
    }

    val expandedShape = remember(sheetRadiusPx) { DockMorphShape(sheetRadiusPx, 0f) }
    val compactShape = remember(sheetRadiusPx) { DockMorphShape(sheetRadiusPx, 1f) }
    val morphShapes = remember(sheetRadiusPx, expandedShape, compactShape) {
        MorphShapeHolder(sheetRadiusPx, expandedShape, compactShape)
    }
    val dockMod = modifier
        .onPlaced { onBoundsChanged(it.boundsInRoot()) }
        .tactile(interactionSource, TactileSize.Control, liquidPress = pressState)
        .liquid(liquidState) {
            val p = progress()
            material(LiquidMaterial.Dock)
            shape = morphShapes.forProgress(p)
            tint = colors.dockTint
            fallbackTint = colors.dockTint.copy(alpha = 0.94f)
            innerShadow = p <= 0.001f || p >= 0.999f
            press = if (p > 0.5f || pressState.isActive) pressState else null
        }
        .graphicsLayer {
            clip = true
            shape = morphShapes.forProgress(progress())
        }

    Layout(
        modifier = dockMod,
        measurePolicy = measurePolicy,
        content = {
            ExpandedDockSlot(progress = progress, content = expandedContent)
            CompactDockSlot(
                progress = progress,
                interactionSource = interactionSource,
                expandLabel = ls.dockExpand,
                onExpand = onExpand,
                content = compactContent,
            )
        },
    )
}

@Composable
private fun ExpandedDockSlot(
    progress: () -> Float,
    content: @Composable BoxScope.() -> Unit,
) {
    val isExpandedInteractive by remember(progress) { derivedStateOf { progress() < 0.4f } }
    Box(
        modifier = Modifier
            .layoutId(EXPANDED_SLOT)
            .fillMaxWidth()
            .graphicsLayer { alpha = (1f - progress() / 0.4f).coerceIn(0f, 1f) }
            .then(if (isExpandedInteractive) Modifier else Modifier.clearAndSetSemantics {})
            .padding(14.dp),
        content = content,
    )
}

@Composable
private fun CompactDockSlot(
    progress: () -> Float,
    interactionSource: MutableInteractionSource,
    expandLabel: String,
    onExpand: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val isCompactInteractive by remember(progress) { derivedStateOf { progress() > 0.5f } }
    Box(
        modifier = Modifier
            .layoutId(COMPACT_SLOT)
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer { alpha = ((progress() - 0.5f) / 0.5f).coerceIn(0f, 1f) }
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

    fun forProgress(p: Float): DockMorphShape = when {
        p <= 0.001f -> expanded
        p >= 0.999f -> compact
        p == lastP && lastShape != null -> lastShape!!
        else -> DockMorphShape(sheetRadiusPx, p).also {
            lastP = p
            lastShape = it
        }
    }
}
