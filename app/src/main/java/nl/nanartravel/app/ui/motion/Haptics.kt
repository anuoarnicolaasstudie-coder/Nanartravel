package nl.nanartravel.app.ui.motion

import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode

/**
 * What a touch means, felt: the app's haptic vocabulary. A screen names the meaning, the type behind it is chosen
 * here once. The phone's own haptics setting applies to all of them.
 */
enum class NanarHaptic(val type: HapticFeedbackType) {
    /** A control is pressed. */
    Press(HapticFeedbackType.SegmentTick),

    /** One step of something that moves in steps: a wheel, a slider. */
    Step(HapticFeedbackType.SegmentFrequentTick),

    /** A drag crosses the point where letting go does something: pull to refresh, a sheet that will snap. */
    Threshold(HapticFeedbackType.GestureThresholdActivate),

    ToggleOn(HapticFeedbackType.ToggleOn),
    ToggleOff(HapticFeedbackType.ToggleOff),

    /** Something was done for good: a trip started, a trip or route saved, fresh times in. */
    Commit(HapticFeedbackType.Confirm),

    /** It did not work: no answer, nothing found. */
    Reject(HapticFeedbackType.Reject),

    /** A change that matters arrives: the first beat of a platform change. */
    Alert(HapticFeedbackType.LongPress),
}

fun HapticFeedback.perform(haptic: NanarHaptic) = performHapticFeedback(haptic.type)

/** A single control point for Android 17's [VibrationEffect.BasicEnvelopeBuilder]. */
data class EnvelopePoint(
    val intensity: Float,
    val sharpness: Float,
    val durationMs: Long,
)

/** Complete envelope shape before hardware clamping; always terminates at zero intensity. */
data class EnvelopeSpec(
    val initialSharpness: Float,
    val points: List<EnvelopePoint>,
)

/**
 * Pure control-point definitions for Android 17 envelope haptics (`USAGE_TOUCH`).
 * All specs terminate at `intensity = 0f` as required by [VibrationEffect.BasicEnvelopeBuilder.build].
 */
object EnvelopeHaptics {
    /** Soft rising swell while a glass control is pressed and held. */
    fun holdSwellPoints(): EnvelopeSpec = EnvelopeSpec(
        initialSharpness = 0.15f,
        points = listOf(
            EnvelopePoint(intensity = 0.22f, sharpness = 0.20f, durationMs = 60L),
            EnvelopePoint(intensity = 0.55f, sharpness = 0.35f, durationMs = 180L),
            EnvelopePoint(intensity = 0.0f, sharpness = 0.20f, durationMs = 45L),
        ),
    )

    /** Tension tick whose sharpness and intensity track a sheet's rubber-band [stretchFraction] (0..1). */
    fun rubberBandPoints(stretchFraction: Float): EnvelopeSpec {
        val s = stretchFraction.coerceIn(0f, 1f)
        val sharpness = (0.25f + 0.65f * s).coerceIn(0f, 1f)
        val peak = (0.18f + 0.42f * s).coerceIn(0f, 1f)
        return EnvelopeSpec(
            initialSharpness = sharpness * 0.6f,
            points = listOf(
                EnvelopePoint(intensity = peak, sharpness = sharpness, durationMs = 22L),
                EnvelopePoint(intensity = 0.0f, sharpness = sharpness * 0.5f, durationMs = 20L),
            ),
        )
    }

    /** Crisp double pulse for [NanarHaptic.Commit] (trip started, route saved, fresh times). */
    fun commitDoublePulsePoints(): EnvelopeSpec = EnvelopeSpec(
        initialSharpness = 0.55f,
        points = listOf(
            EnvelopePoint(intensity = 0.65f, sharpness = 0.70f, durationMs = 20L),
            EnvelopePoint(intensity = 0.0f, sharpness = 0.35f, durationMs = 24L),
            EnvelopePoint(intensity = 0.90f, sharpness = 0.85f, durationMs = 24L),
            EnvelopePoint(intensity = 0.0f, sharpness = 0.40f, durationMs = 28L),
        ),
    )

    /** Clamps [spec] to hardware [minDurationMs]..[maxDurationMs] and [maxPoints], guaranteeing a 0-intensity end. */
    fun clampSpec(
        spec: EnvelopeSpec,
        minDurationMs: Long = 10L,
        maxDurationMs: Long = 1000L,
        maxPoints: Int = 16,
    ): EnvelopeSpec {
        val safeMin = minDurationMs.coerceAtLeast(1L)
        val safeMax = maxDurationMs.coerceAtLeast(safeMin)
        val limit = maxPoints.coerceAtLeast(1)
        val trimmed = spec.points.take(limit).map { p ->
            EnvelopePoint(
                intensity = p.intensity.coerceIn(0f, 1f),
                sharpness = p.sharpness.coerceIn(0f, 1f),
                durationMs = p.durationMs.coerceIn(safeMin, safeMax),
            )
        }.toMutableList()
        if (trimmed.isEmpty()) {
            trimmed += EnvelopePoint(0f, 0f, safeMin)
        } else if (trimmed.last().intensity != 0f) {
            val last = trimmed.last()
            trimmed[trimmed.lastIndex] = last.copy(intensity = 0f)
        }
        return EnvelopeSpec(spec.initialSharpness.coerceIn(0f, 1f), trimmed)
    }
}

/** Plays Android 17 envelope haptics with `USAGE_TOUCH` when supported, falling back to [HapticFeedbackType]. */
@Stable
class NanarEnvelopeHaptics(
    private val vibrator: Vibrator?,
    private val fallback: HapticFeedback,
) {
    val supportsEnvelope: Boolean = vibrator?.areEnvelopeEffectsSupported() == true

    private val touchAttributes: VibrationAttributes by lazy {
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)
    }

    fun playHoldSwell() {
        if (!playEnvelope(EnvelopeHaptics.holdSwellPoints())) {
            fallback.perform(NanarHaptic.Press)
        }
    }

    fun playRubberBand(stretchFraction: Float) {
        if (!playEnvelope(EnvelopeHaptics.rubberBandPoints(stretchFraction))) {
            fallback.perform(NanarHaptic.Step)
        }
    }

    fun playCommit() {
        if (!playEnvelope(EnvelopeHaptics.commitDoublePulsePoints())) {
            fallback.perform(NanarHaptic.Commit)
        }
    }

    fun perform(haptic: NanarHaptic) {
        if (haptic == NanarHaptic.Commit && supportsEnvelope) {
            playCommit()
        } else {
            fallback.perform(haptic)
        }
    }

    private fun playEnvelope(raw: EnvelopeSpec): Boolean {
        val v = vibrator ?: return false
        if (!supportsEnvelope) return false
        val info = v.envelopeEffectInfo
        val clamped = EnvelopeHaptics.clampSpec(
            spec = raw,
            minDurationMs = info.minControlPointDurationMillis,
            maxDurationMs = info.maxControlPointDurationMillis,
            maxPoints = info.maxSize,
        )
        val builder = VibrationEffect.BasicEnvelopeBuilder()
            .setInitialSharpness(clamped.initialSharpness)
        for (p in clamped.points) {
            builder.addControlPoint(p.intensity, p.sharpness, p.durationMs)
        }
        return try {
            v.vibrate(builder.build(), touchAttributes)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}

val LocalEnvelopeHaptics = staticCompositionLocalOf<NanarEnvelopeHaptics?> { null }

@Composable
fun rememberEnvelopeHaptics(): NanarEnvelopeHaptics {
    val context = LocalContext.current
    val fallback = LocalHapticFeedback.current
    val inspection = LocalInspectionMode.current
    return remember(context, fallback, inspection) {
        val vibrator = if (inspection) null else context.getSystemService(Vibrator::class.java)
        NanarEnvelopeHaptics(vibrator, fallback)
    }
}
