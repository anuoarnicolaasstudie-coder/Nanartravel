package nl.nanartravel.app.ui.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import java.time.LocalTime
import kotlin.math.roundToInt
import nl.nanartravel.app.ui.components.LocalNanarPowerState
import nl.nanartravel.app.ui.motion.LocalAmbientClock
import nl.nanartravel.app.ui.motion.NanarSprings

/** Delay/disruption mood for [LivingCanvas] colour fields. */
enum class LivingCanvasMood { CALM, WARNING, SEVERE }

/**
 * The three soft colour fields behind the glass: top-left (time of day / delay mood),
 * mid-right (secondary atmosphere), and lower foot (next journey's line colour).
 */
@Immutable
data class LivingCanvasFields(
    val primary: Color,
    val secondary: Color,
    val foot: Color,
)

/**
 * Resolves [LivingCanvasFields] from content ([lineColor], [mood], [hourOfDay]),
 * clamping every field alpha to [CanvasFieldTokens.maxAlpha] (<= 28% dark / <= 22% light).
 */
fun resolveCanvasFields(
    colors: NanarDesignColors,
    lineColor: Color? = null,
    mood: LivingCanvasMood = LivingCanvasMood.CALM,
    hourOfDay: Int = LocalTime.now().hour,
): LivingCanvasFields {
    val tokens = colors.canvasFields
    val cap = tokens.maxAlpha
    val (timePrimary, timeSecondary) = when (hourOfDay) {
        in 5..10 -> tokens.tertiary to tokens.primary
        in 11..16 -> tokens.primary to tokens.secondary
        in 17..21 -> tokens.tertiary to tokens.secondary
        else -> tokens.secondary to tokens.primary
    }
    val primary = when (mood) {
        LivingCanvasMood.SEVERE -> colors.delayRed
        LivingCanvasMood.WARNING -> colors.amber
        LivingCanvasMood.CALM -> timePrimary
    }
    val foot = lineColor ?: when (mood) {
        LivingCanvasMood.SEVERE -> colors.delayRed
        LivingCanvasMood.WARNING -> colors.amber
        LivingCanvasMood.CALM -> tokens.tertiary
    }
    return LivingCanvasFields(
        primary = primary.capAlpha(cap),
        secondary = timeSecondary.capAlpha(cap * 0.85f),
        foot = foot.capAlpha(cap),
    )
}

private fun Color.capAlpha(maxAlpha: Float): Color =
    copy(alpha = (if (alpha == 1f) maxAlpha else alpha.coerceAtMost(maxAlpha)).coerceAtLeast(0f))

/**
 * Living background canvas: soft content-driven colour fields plus a subtle top sheen over [NanarDesignColors.canvas].
 * Drifts slowly on [LocalAmbientClock] (stepped at 5 Hz), stands still under reduced motion, and turns off in low power.
 */
@Composable
fun LivingCanvas(
    modifier: Modifier = Modifier,
    fields: LivingCanvasFields = resolveCanvasFields(NanarDesign.colors),
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(modifier = modifier.fillMaxSize().livingCanvas(fields), content = content)
}

@Composable
fun Modifier.livingCanvas(fields: LivingCanvasFields): Modifier {
    val colors = NanarDesign.colors
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val reducedMotion = NanarDesign.reducedMotion || LocalInspectionMode.current
    val clock = LocalAmbientClock.current
    val canDrift = !lowPower && !reducedMotion

    if (canDrift) {
        DisposableEffect(clock) {
            val unsubscribe = clock.subscribe()
            onDispose { unsubscribe() }
        }
    }

    val cap = colors.canvasFields.maxAlpha
    val spec = if (reducedMotion || lowPower) snap<Color>() else NanarSprings.calm<Color>()
    val cPrimary by animateColorAsState(fields.primary.capAlpha(cap), spec, label = "canvasPrimary")
    val cSecondary by animateColorAsState(fields.secondary.capAlpha(cap), spec, label = "canvasSecondary")
    val cFoot by animateColorAsState(fields.foot.capAlpha(cap), spec, label = "canvasFoot")

    val frameMod = if (canDrift) preferredFrameRate(FrameRateCategory.Normal) else this
    return frameMod.drawWithCache {
        val bg = colors.canvas
        val sheenColor = colors.canvasFields.sheen
        val sheenBrush = Brush.verticalGradient(0f to sheenColor, 0.55f to Color.Transparent)
        val primaryBlob = if (lowPower) null else createGlowBlob(cPrimary)
        val secondaryBlob = if (lowPower) null else createGlowBlob(cSecondary)
        val footBlob = if (lowPower) null else createGlowBlob(cFoot)

        onDrawBehind {
            drawRect(bg)
            if (!lowPower && primaryBlob != null && secondaryBlob != null && footBlob != null) {
                val drift = if (canDrift && clock.running) size.minDimension * 0.045f else 0f
                val w1 = if (drift > 0f) clock.steppedWave(DRIFT_PERIOD_MS, DRIFT_STEPS, 0.0f) else 0f
                val w2 = if (drift > 0f) clock.steppedWave(DRIFT_PERIOD_MS, DRIFT_STEPS, 0.33f) else 0f
                val w3 = if (drift > 0f) clock.steppedWave(DRIFT_PERIOD_MS, DRIFT_STEPS, 0.67f) else 0f

                drawBlob(primaryBlob, size.width * 0.14f + drift * w1, size.height * 0.08f + drift * w2, size.width * 1.1f)
                drawBlob(secondaryBlob, size.width * 0.90f - drift * w2, size.height * 0.36f + drift * w3, size.width * 0.95f)
                drawBlob(footBlob, size.width * 0.38f + drift * w3, size.height * 0.95f - drift * w1, size.width * 1.15f)
                drawRect(sheenBrush)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBlob(
    blob: ImageBitmap,
    cx: Float,
    cy: Float,
    radius: Float,
) {
    val diameter = (radius * 2f).roundToInt().coerceAtLeast(1)
    val left = (cx - radius).roundToInt()
    val top = (cy - radius).roundToInt()
    drawImage(
        image = blob,
        dstOffset = IntOffset(left, top),
        dstSize = IntSize(diameter, diameter),
        filterQuality = FilterQuality.Low,
    )
}

private fun createGlowBlob(color: Color): ImageBitmap {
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

private const val DRIFT_PERIOD_MS = 18_000
private const val DRIFT_STEPS = 90
