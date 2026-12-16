package nl.nanartravel.app.ui.kit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.blurredCardBorder
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.design.nanarCardShape
import nl.nanartravel.app.ui.design.nanarGroupedShape
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile

/** Lazy bounds reader for sheet-expand origins; queries layout coordinates only on tap instead of every scroll frame. */
@Stable
class BoundsCapture {
    internal var node: Modifier.Node? = null

    fun boundsInRoot(): Rect? {
        val current = node ?: return null
        if (!current.isAttached) return null
        val coords = current.requireLayoutCoordinates()
        return if (coords.isAttached) coords.boundsInRoot() else null
    }
}

fun Modifier.captureBounds(capture: BoundsCapture): Modifier = this then CaptureBoundsElement(capture)

private data class CaptureBoundsElement(val capture: BoundsCapture) : ModifierNodeElement<CaptureBoundsNode>() {
    override fun create() = CaptureBoundsNode(capture)
    override fun update(node: CaptureBoundsNode) {
        if (node.capture !== capture) {
            if (node.capture.node === node) node.capture.node = null
            node.capture = capture
            if (node.isAttached) capture.node = node
        }
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "captureBounds"
    }
}

private class CaptureBoundsNode(var capture: BoundsCapture) : Modifier.Node() {
    override fun onAttach() {
        capture.node = this
    }
    override fun onDetach() {
        if (capture.node === this) capture.node = null
    }
}

/**
 * Translucent One UI card with a top-lit rim and subtle top sheen (never live backdrop blur).
 * With [onClick], applies [TactileSize.Card] lean and blooming press light.
 */
@Composable
fun LiquidCard(
    modifier: Modifier = Modifier,
    shape: Shape = nanarCardShape(),
    color: Color = NanarDesign.colors.card,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    clipContent: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = NanarDesign.colors
    val isBlurred = NanarDesign.designStyle.isBlurredGlass
    val rimTop = remember(c.rimLight) { c.rimLight.copy(alpha = c.rimLight.alpha * 0.20f) }
    val rimStrokeTop = remember(c.rimLight) { c.rimLight.copy(alpha = c.rimLight.alpha * 0.45f) }
    val rimHairline = c.hairline
    val interactive = LocalLiquidInteractive.current
    val interactionSource = if (onClick != null) remember { MutableInteractionSource() } else null
    val tactileMod = if (interactive && interactionSource != null) {
        Modifier.tactile(interactionSource, TactileSize.Card, NanarHaptic.Press)
    } else {
        Modifier
    }
    val clickMod = if (interactive && interactionSource != null && onClick != null) {
        Modifier.clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .then(tactileMod)
            .let { if (clipContent) it.clip(shape) else it }
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val stroke = Stroke(width = 0.75.dp.toPx())
                if (isBlurred) {
                    val border = c.blurredCardBorder
                    onDrawBehind {
                        drawOutline(outline, color)
                        drawOutline(outline, border, style = stroke)
                    }
                } else {
                    val fillAndSheen = Brush.verticalGradient(
                        0f to rimTop.compositeOver(color),
                        0.42f to color,
                        1f to color,
                    )
                    val rim = if (c.isDark) {
                        Brush.verticalGradient(listOf(rimStrokeTop, rimHairline))
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                rimHairline.copy(alpha = rimHairline.alpha * 0.75f),
                                rimHairline.copy(alpha = (rimHairline.alpha * 1.25f).coerceAtMost(0.18f)),
                            ),
                        )
                    }
                    onDrawBehind {
                        drawOutline(outline, fillAndSheen)
                        drawOutline(outline, rim, style = stroke)
                    }
                }
            }
            .then(clickMod)
            .padding(contentPadding),
        content = content,
    )
}
/** One UI grouped list container separating adjacent [ListRow]s by [spacing]. */
@Composable
fun RowGroup(
    modifier: Modifier = Modifier,
    spacing: Dp = 2.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/**
 * Grouped One UI list row with [groupedSquircle] corners, optional [leading] / [trailing] slots,
 * and [TactileSize.Card] lean when [onClick] is provided.
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    index: Int = 0,
    count: Int = 1,
    color: Color = NanarDesign.colors.card,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    onClick: (() -> Unit)? = null,
) {
    val c = NanarDesign.colors
    LiquidCard(
        modifier = modifier.fillMaxWidth(),
        shape = nanarGroupedShape(index, count),
        color = color,
        contentPadding = contentPadding,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (leading != null) leading()
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) trailing()
        }
    }
}
