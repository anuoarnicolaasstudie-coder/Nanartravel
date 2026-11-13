package nl.nanartravel.app.ui.motion

import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.preferredFrameRate

/**
 * Hints a high refresh rate while a spring or tactile gesture is actively animating ([active] == true),
 * dropping back to the default category once settled so idle screens stay energy-efficient.
 */
fun Modifier.springFrameRate(active: Boolean): Modifier =
    preferredFrameRate(if (active) FrameRateCategory.High else FrameRateCategory.Default)
