package nl.nanartravel.app.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import kotlin.math.PI
import kotlin.math.sin
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.motion.LocalAmbientClock

private const val BREATH_MS = 2400
private const val BREATH_STEPS = 12
private const val HALO_METRES = 28.0

/**
 * A soft halo under a live vehicle that breathes on the app's shared clock, so a vehicle that is really there reads
 * as alive. The map draws outside Compose and redraws for every change, so the breath is stepped: [BREATH_STEPS]
 * sizes per [BREATH_MS], about five redraws a second, not one per frame. Still when the clock stops (low power,
 * "Minder effecten", the app off screen).
 */
@Composable
internal fun LiveVehicleHalo(position: LatLng, color: Color) {
    val clock = LocalAmbientClock.current
    val still = LocalNanarPowerState.current.isLowPowerEffective || NanarDesign.reducedMotion
    if (!still) {
        DisposableEffect(clock) {
            val done = clock.subscribe()
            onDispose { done() }
        }
    }
    val step by remember(clock, still) {
        derivedStateOf { if (!still && clock.running) (clock.phase(BREATH_MS) * BREATH_STEPS).toInt() else 0 }
    }
    val breath = (sin(step.toDouble() / BREATH_STEPS * 2 * PI) + 1.0) / 2.0
    Circle(
        center = position,
        radius = HALO_METRES * (1.0 + 0.45 * breath),
        fillColor = color.copy(alpha = 0.22f * (1f - 0.5f * breath.toFloat())),
        strokeColor = Color.Transparent,
        strokeWidth = 0f,
        zIndex = 0.5f,
    )
}
