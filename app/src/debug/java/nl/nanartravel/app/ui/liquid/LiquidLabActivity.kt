package nl.nanartravel.app.ui.liquid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.design.rememberNanarPowerState
import nl.nanartravel.app.ui.motion.LocalAmbientClock
import nl.nanartravel.app.ui.motion.rememberAmbientClock

/** Debug-only launcher activity for interactive shader tuning in [LiquidLabScreen]. */
class LiquidLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        setContent {
            val view = LocalView.current
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
            NanarDesignTheme(themeMode = ThemeMode.DARK) {
                val power = rememberNanarPowerState(manualLowPower = false)
                val clock = rememberAmbientClock(lowPower = false)
                val light = remember { LiquidLight() }
                CompositionLocalProvider(
                    LocalNanarPowerState provides power,
                    LocalAmbientClock provides clock,
                    LocalLiquidLight provides light,
                    LocalGlassIntensity provides GlassIntensity.BALANCED,
                ) {
                    LiquidLabScreen()
                }
            }
        }
    }
}
