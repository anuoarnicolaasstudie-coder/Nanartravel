package nl.nanartravel.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.max
import nl.nanartravel.app.ui.theme.Nanar

private val BehindBlur = 28.dp

/** Below half a pixel a blur is invisible: draw the app as it is. */
private const val NO_BLUR_PX = 0.5f

/**
 * Glass needs light behind it: under a sheet the app's colours are lifted a little (more saturated, and in the dark
 * theme brighter), so the cards and glows behind show through the sheet's glass instead of reading as grey.
 */
private fun liftFor(dark: Boolean): ColorFilter {
    val m = ColorMatrix().apply { setToSaturation(if (dark) 1.5f else 1.35f) }
    if (dark) m.timesAssign(ColorMatrix().apply { setToScale(1.18f, 1.18f, 1.18f, 1f) })
    return ColorFilter.colorMatrix(m)
}

private val DarkLift = liftFor(dark = true)
private val LightLift = liftFor(dark = false)

/**
 * Blurs the app behind the open sheet, following it frame by frame. A full-size blur of the whole screen cost a
 * phone some 16 ms on every frame a sheet drew, so the app is recorded once, drawn into a small layer that carries
 * the blur, and that is stretched back over the screen. The same small layer is the sheets' backdrop
 * ([LiquidSheetHost.behindLayer]): their glass costs no second blur. Without [enabled] (low power) it draws the app
 * unchanged.
 */
@Composable
internal fun Modifier.sheetBehindBlur(host: LiquidSheetHost, enabled: Boolean): Modifier {
    if (!enabled) {
        host.behindLayer = null
        return this
    }
    val app = rememberGraphicsLayer()
    val small = rememberGraphicsLayer()
    val lift = if (Nanar.colors.isDark) DarkLift else LightLift
    return drawWithContent {
        val scale = BEHIND_BLUR_SCALE
        val radius = BehindBlur.toPx() * host.progress * scale
        if (radius < NO_BLUR_PX * scale) {
            host.behindLayer = null
            drawContent()
            return@drawWithContent
        }
        app.record { this@drawWithContent.drawContent() }
        // Equal effects are not applied again, so a sheet at rest keeps its blur.
        small.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        small.colorFilter = lift
        val w = max(1, ceil(size.width * scale).toInt())
        val h = max(1, ceil(size.height * scale).toInt())
        small.record(IntSize(w, h)) {
            scale(scale, scale, Offset.Zero) { drawLayer(app) }
        }
        host.behindLayer = small
        scale(1f / scale, 1f / scale, Offset.Zero) { drawLayer(small) }
    }
}
