package nl.nanartravel.app.ui.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import nl.nanartravel.app.ui.motion.LocalAmbientClock

/**
 * Reusable root canvas modifier.
 * When OBSIDIAN is active in dark mode: pure #000000 with NO ambient radial glow (OLED off).
 * In light mode: crisp #FFFFFF.
 * For themes with ambient glow: draws palette.canvas with ambient glow blobs on LocalAmbientClock.
 */
@Composable
fun Modifier.nanarScreenCanvas(): Modifier {
    val palette = LocalNanarGlassPalette.current
    val blurred = NanarDesign.designStyle.isBlurredGlass
    val glow = if (blurred) null else palette.ambientGlow
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val reducedMotion = NanarDesign.reducedMotion || LocalInspectionMode.current
    val clock = LocalAmbientClock.current
    val canDrift = glow != null && !lowPower && !reducedMotion

    return drawWithCache {
        val bg = palette.canvas
        val primaryColor = if (palette.isDark) glow?.primary else glow?.primary?.copy(alpha = 0.20f)
        val secondaryColor = if (palette.isDark) glow?.secondary else glow?.secondary?.copy(alpha = 0.17f)
        val primaryBlob = if (primaryColor != null && !lowPower) createThemeGlowBlob(primaryColor) else null
        val secondaryBlob = if (secondaryColor != null && !lowPower) createThemeGlowBlob(secondaryColor) else null

        onDrawBehind {
            drawRect(bg)
            if (glow != null && !lowPower && primaryBlob != null && secondaryBlob != null) {
                val drift = if (canDrift && clock.running) size.minDimension * 0.045f else 0f
                val w1 = if (drift > 0f) clock.steppedWave(18_000, 90, 0.0f) else 0f
                val w2 = if (drift > 0f) clock.steppedWave(18_000, 90, 0.5f) else 0f
                drawScreenBlob(primaryBlob, size.width * 0.20f + drift * w1, size.height * 0.15f + drift * w2, size.width * 0.95f)
                drawScreenBlob(secondaryBlob, size.width * 0.85f - drift * w2, size.height * 0.50f + drift * w1, size.width * 0.90f)
            }
        }
    }
}

/**
 * Liquid glass card surface with directional linear gradient specular rim borders and fill.
 */
@Composable
fun Modifier.liquidGlassCard(
    shape: Shape,
    isFloating: Boolean = false,
    borderWidth: Dp = 1.dp,
): Modifier {
    val palette = LocalNanarGlassPalette.current
    val blurred = NanarDesign.designStyle.isBlurredGlass
    val colors = NanarDesign.colors
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val fill = if (isFloating) palette.floatingSurfaceFill else palette.surfaceFill
        val rim = Brush.linearGradient(palette.borderGradient)
        val stroke = Stroke(width = (if (blurred) 0.75.dp else borderWidth).toPx())
        onDrawBehind {
            drawOutline(outline, fill)
            if (blurred) {
                drawOutline(outline, colors.blurredCardBorder, style = stroke)
            } else {
                drawOutline(outline, rim, style = stroke)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawScreenBlob(
    blob: ImageBitmap, cx: Float, cy: Float, radius: Float,
) {
    val d = (radius * 2f).roundToInt().coerceAtLeast(1)
    drawImage(
        image = blob,
        dstOffset = IntOffset((cx - radius).roundToInt(), (cy - radius).roundToInt()),
        dstSize = IntSize(d, d),
        filterQuality = FilterQuality.Low,
    )
}

private fun createThemeGlowBlob(color: Color): ImageBitmap {
    val size = 128
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = size / 2f
    val paint = Paint().apply {
        isDither = true
        shader = RadialGradient(c, c, c, color.toArgb(), color.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
    }
    Canvas(bitmap).drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
    return bitmap.asImageBitmap()
}
