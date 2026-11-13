package nl.nanartravel.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.ceil
import kotlin.math.max
import nl.nanartravel.app.ui.glass.GlassDepth
import nl.nanartravel.app.ui.glass.GlassShaders
import nl.nanartravel.app.ui.glass.LocalGlassIntensity
import nl.nanartravel.app.ui.glass.atIntensity
import nl.nanartravel.app.ui.theme.NanarColors

/**
 * A sheet's glass: the app behind it, already blurred ([LiquidSheetHost.behindLayer]), drawn exactly where it shows
 * behind the sheet and bent at the rim by the lens, under a tint. No second blur: the lens runs on a quarter-size copy
 * of the sheet's area. A short sheet is clearer, a tall one more opaque, as text over more of the app needs calmer
 * glass. [solid] (low power, previews) is the opaque sheet colour.
 */
@Composable
internal fun Modifier.sheetGlassFill(host: LiquidSheetHost, solid: Boolean, colors: NanarColors): Modifier {
    if (solid) return background(colors.sheetSolid)
    val glass = rememberGraphicsLayer()
    val pane = remember { PaneState() }
    val intensity = LocalGlassIntensity.current
    val (clear, calm) = if (colors.isDark) 0.58f to 0.84f else 0.70f to 0.88f
    return this
        .onGloballyPositioned { pane.topLeft = it.positionInRoot() }
        .drawBehind {
            val behind = host.behindLayer
            if (behind != null) {
                val q = BEHIND_BLUR_SCALE
                val w = max(1, ceil(size.width * q).toInt())
                val h = max(1, ceil(size.height * q).toInt())
                val s = host.behindScale
                val centre = Offset(host.sceneSize.width / 2f, host.sceneSize.height / 2f)
                val topLeft = pane.topLeft
                glass.record(IntSize(w, h)) {
                    // Quarter-size sheet pixels <- sheet <- screen <- the shrunk app <- its quarter-size blur.
                    scale(q, q, Offset.Zero) {
                        translate(-topLeft.x, -topLeft.y) {
                            scale(s, s, centre) {
                                scale(1f / q, 1f / q, Offset.Zero) { drawLayer(behind) }
                            }
                        }
                    }
                }
                if (pane.lensFor != size) {
                    pane.lensFor = size
                    glass.renderEffect = GlassShaders.liquid(
                        depth = GlassDepth.Sheet,
                        rect = floatArrayOf(0f, 0f, w.toFloat(), h.toFloat()),
                        radius = 28.dp.toPx() * q,
                        density = density,
                        scale = q,
                        strength = intensity.bendScale,
                    ).asComposeRenderEffect()
                }
                scale(1f / q, 1f / q, Offset.Zero) { drawLayer(glass) }
            }
            val tall = if (host.sceneSize.height > 0f) (size.height / host.sceneSize.height).coerceIn(0f, 1f) else 1f
            drawRect(colors.sheetGlass.copy(alpha = lerp(clear, calm, tall)).atIntensity(intensity))
        }
}

private class PaneState {
    var topLeft: Offset = Offset.Zero
    var lensFor: Size = Size.Unspecified
}
