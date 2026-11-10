package nl.nanartravel.app

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nl.nanartravel.app.alerts.PlatformNotifier
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.NanartravelApp
import nl.nanartravel.app.ui.components.AppTab
import nl.nanartravel.app.ui.i18n.LocalAppStrings
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.NanartravelTheme

class MainActivity : ComponentActivity() {
    /** The saved trip a tapped reminder notification asks to open. */
    private var openTripId by mutableStateOf<Long?>(null)

    /** The tab an app shortcut asked for. */
    private var openTab by mutableStateOf<AppTab?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only on a fresh start: after a rotation the same intent must not reopen the trip.
        if (savedInstanceState == null) {
            openTripId = intent.scheduledTripId()
            openTab = intent.requestedTab()
        }
        enableEdgeToEdge()
        requestHighRefreshRate()
        // The floating bar's own blur keeps the navigation area legible; no system scrim on top of it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val container = (application as NanartravelApplication).container

        setContent {
            val themeMode by container.settings.themeMode.collectAsStateWithLifecycle()
            val language by container.settings.language.collectAsStateWithLifecycle()

            CompositionLocalProvider(LocalAppStrings provides stringsFor(language)) {
                NanartravelTheme(themeMode = themeMode) {
                    val isDark = Nanar.colors.isDark
                    val view = LocalView.current
                    if (!view.isInEditMode) {
                        SideEffect {
                            val window = (view.context as Activity).window
                            val controller = WindowCompat.getInsetsController(window, view)
                            controller.isAppearanceLightStatusBars = !isDark
                            controller.isAppearanceLightNavigationBars = !isDark
                        }
                    }

                    NanartravelApp(
                        container = container,
                        themeMode = themeMode,
                        onCycleTheme = {
                            val next = when (themeMode) {
                                ThemeMode.DARK -> ThemeMode.LIGHT
                                ThemeMode.LIGHT -> ThemeMode.SYSTEM
                                ThemeMode.SYSTEM -> ThemeMode.DARK
                            }
                            container.settings.setThemeMode(next)
                        },
                        openTripId = openTripId,
                        onTripOpened = { openTripId = null },
                        openTab = openTab,
                        onTabOpened = { openTab = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openTripId = intent.scheduledTripId()
        openTab = intent.requestedTab()
    }

    private fun Intent.requestedTab(): AppTab? =
        getStringExtra(EXTRA_TAB)?.let { name -> AppTab.entries.firstOrNull { it.name == name } }

    private companion object {
        const val EXTRA_TAB = "nl.nanartravel.app.extra.TAB"
    }

    private fun requestHighRefreshRate() {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        } ?: return
        val current = display.mode ?: return
        val best = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate }
            ?: return
        if (best.modeId != current.modeId) {
            window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
        }
    }

    private fun Intent.scheduledTripId(): Long? =
        if (hasExtra(PlatformNotifier.EXTRA_SCHEDULED_TRIP_ID)) {
            getLongExtra(PlatformNotifier.EXTRA_SCHEDULED_TRIP_ID, -1)
        } else {
            null
        }
}
