package nl.nanartravel.app.ui.design

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * Whether the app should go easy on the battery: the phone's battery saver is on, or the traveller chose
 * "Minder effecten" in Settings. Liquid glass then falls back to its opaque tint and decorative pulses stop.
 */
@Stable
class NanarPowerState(isOsBatterySaverInitial: Boolean, isManualLowPowerInitial: Boolean) {
    var isOsBatterySaver by mutableStateOf(isOsBatterySaverInitial)
        internal set

    var isManualLowPowerMode by mutableStateOf(isManualLowPowerInitial)
        internal set

    val isLowPowerEffective: Boolean
        get() = isOsBatterySaver || isManualLowPowerMode
}

val LocalNanarPowerState = compositionLocalOf {
    NanarPowerState(isOsBatterySaverInitial = false, isManualLowPowerInitial = false)
}

/**
 * Create once at the root. Follows the phone's battery saver and the setting passed in as [manualLowPower].
 *
 * It never picks a display mode: One UI already runs the app at the refresh rate the traveller chose under
 * Motion smoothness. It hints that a normal frame rate is enough while saving power.
 */
@Composable
fun rememberNanarPowerState(manualLowPower: Boolean): NanarPowerState {
    val context = LocalContext.current
    val view = LocalView.current
    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    val state = remember(powerManager) {
        NanarPowerState(
            isOsBatterySaverInitial = powerManager?.isPowerSaveMode == true,
            isManualLowPowerInitial = manualLowPower,
        )
    }
    SideEffect {
        if (state.isManualLowPowerMode != manualLowPower) state.isManualLowPowerMode = manualLowPower
    }

    DisposableEffect(context, powerManager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                state.isOsBatterySaver = powerManager?.isPowerSaveMode == true
            }
        }
        context.registerReceiver(
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            Context.RECEIVER_NOT_EXPORTED,
        )
        state.isOsBatterySaver = powerManager?.isPowerSaveMode == true
        onDispose { context.unregisterReceiver(receiver) }
    }

    LifecycleResumeEffect(powerManager) {
        state.isOsBatterySaver = powerManager?.isPowerSaveMode == true
        onPauseOrDispose { }
    }

    val lowPower = state.isLowPowerEffective
    DisposableEffect(lowPower, view) {
        view.requestedFrameRate = if (lowPower) {
            View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL
        } else {
            View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
        }
        onDispose { }
    }
    return state
}
