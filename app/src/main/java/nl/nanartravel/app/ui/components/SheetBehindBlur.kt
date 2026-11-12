package nl.nanartravel.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.max

private val BehindBlur = 28.dp

/** The app is blurred at a quarter of its size: the same look under this much blur, a sixteenth of the work. */
private const val BLUR_SCALE = 0.25f

/** Below half a pixel a blur is invisible: draw the app as it is. */
private const val NO_BLUR_PX = 0.5f

/**
 * Blurs the app behind the open sheet, following it frame by frame. A full-size blur of the whole screen cost a
 * phone some 16 ms on every frame a sheet drew, so the app is recorded once, drawn into a small layer that carries
 * the blur, and that is stretched back over the screen. Without [enabled] (before Android 12, low power) it draws
 * the app unchanged.
 */
@Composable
internal fun Modifier.sheetBehindBlur(host: LiquidSheetHost, enabled: Boolean): Modifier {
    if (!enabled) return this
    val app = rememberGraphicsLayer()
    val small = rememberGraphicsLayer()
    return drawWithContent {
        val radius = BehindBlur.toPx() * host.progress * BLUR_SCALE
        if (radius < NO_BLUR_PX * BLUR_SCALE) {
            drawContent()
            return@drawWithContent
        }
        app.record { this@drawWithContent.drawContent() }
        // Equal effects are not applied again, so a sheet at rest keeps its blur.
        small.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        val w = max(1, ceil(size.width * BLUR_SCALE).toInt())
        val h = max(1, ceil(size.height * BLUR_SCALE).toInt())
        small.record(IntSize(w, h)) {
            scale(BLUR_SCALE, BLUR_SCALE, Offset.Zero) { drawLayer(app) }
        }
        scale(1f / BLUR_SCALE, 1f / BLUR_SCALE, Offset.Zero) { drawLayer(small) }
    }
}
