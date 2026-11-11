package nl.nanartravel.app.ui.motion

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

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
