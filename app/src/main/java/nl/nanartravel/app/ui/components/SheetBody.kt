package nl.nanartravel.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.glass.BackdropState
import nl.nanartravel.app.ui.glass.GlassDepth
import nl.nanartravel.app.ui.glass.backdropSource
import nl.nanartravel.app.ui.glass.liquidGlass
import nl.nanartravel.app.ui.glass.frostedGlass
import nl.nanartravel.app.ui.glass.rememberBackdropState
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.SheetMotion
import nl.nanartravel.app.ui.theme.Nanar

/** The floating handle's height: 10 dp above and below its 4 dp pill. */
internal val SheetHandleHeight = 24.dp

/** How far content dissolves under the handle, and how tall the soft band above the footer is. */
private val TopEdgeDepth = 20.dp
private val FooterFade = 18.dp
private val FooterGap = 12.dp

/** Room a sheet's floating handle and footer take. A sheet adds it inside its scroll: see [sheetInsets]. */
@Immutable
data class SheetInsets(val top: Dp, val bottom: Dp)

val LocalSheetInsets = compositionLocalOf { SheetInsets(0.dp, 0.dp) }

/** What scrolls in the sheet, for glass in its footer to sample ([controlCapsule]). Null anywhere else. */
val LocalSheetBackdrop = staticCompositionLocalOf<BackdropState?> { null }

/**
 * Several controls on one piece of glass, as Apple groups them: in a sheet's footer it is real glass over what scrolls
 * under it, elsewhere a glass capsule without a live blur. Each control inside keeps its own 48 dp target.
 */
@Composable
fun Modifier.controlCapsule(): Modifier {
    val c = Nanar.colors
    val backdrop = LocalSheetBackdrop.current ?: return glassControl(c.cardElevated, PillShape)
    return liquidGlass(c, backdrop, PillShape, GlassDepth.Control, tint = c.glassTint, fallbackTint = c.glassFallback)
}

/**
 * Padding for a sheet's main column, inside its scroll: the first item rests under the handle and the last above the
 * footer, while everything scrolls under both. Outside a liquid sheet (previews) it is nothing.
 */
fun Modifier.sheetInsets(): Modifier = composed {
    val insets = LocalSheetInsets.current
    padding(top = insets.top, bottom = insets.bottom)
}

private val TopMask = Brush.verticalGradient(0f to Color.Black, 0.5f to Color.Black.copy(alpha = 0.8f), 1f to Color.Transparent)
private val BottomMask = Brush.verticalGradient(0f to Color.Transparent, 0.22f to Color.Black)

/**
 * The inside of a sheet: its content at full height, and floating over it the handle (on a band of glass the content
 * dissolves under) and the [footer] (glass that the content scrolls under). Both sample the sheet's own content, so
 * the glass shows what moves beneath it. Without blur they fall back to the opaque sheet colour, faded the same way.
 */
@Composable
internal fun ColumnScope.SheetBody(
    motion: SheetMotion,
    dismiss: () -> Unit,
    entrance: Modifier,
    footer: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Nanar.colors
    val inner = rememberBackdropState()
    val density = LocalDensity.current
    var footerPx by remember { mutableIntStateOf(0) }
    val footerHeight by animateDpAsState(with(density) { footerPx.toDp() }, NanarSprings.fluidMorph(), label = "footer")
    val insets = SheetInsets(top = SheetHandleHeight, bottom = if (footer == null) FooterGap else footerHeight + 4.dp)
    Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
        CompositionLocalProvider(LocalOneUiSheetDismiss provides dismiss, LocalSheetInsets provides insets) {
            Column(Modifier.fillMaxWidth().morphContent(motion).then(entrance).backdropSource(inner), content = content)
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(SheetHandleHeight + TopEdgeDepth)
                    .morphContent(motion)
                    .frostedGlass(inner, RectangleShape, c.sheetGlass.copy(alpha = 0.6f), c.sheetSolid, blurRadius = 14.dp, mask = TopMask),
            )
            Box(Modifier.align(Alignment.TopCenter).morphContent(motion)) { SheetDragHandle() }
            if (footer != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { footerPx = it.height }
                        .morphContent(motion)
                        .frostedGlass(inner, RectangleShape, c.dockGlass, c.sheetSolid, blurRadius = 18.dp, mask = BottomMask)
                        .padding(top = FooterFade),
                ) { CompositionLocalProvider(LocalSheetBackdrop provides inner) { footer() } }
            }
        }
    }
}
