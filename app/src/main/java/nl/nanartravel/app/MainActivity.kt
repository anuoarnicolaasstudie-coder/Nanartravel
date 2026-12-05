package nl.nanartravel.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nl.nanartravel.app.alerts.PlatformNotifier
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.NanartravelApp
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.i18n.LocalAppStrings
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.ui.shell.AppTab
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Station

class MainActivity : ComponentActivity() {
    /** The saved trip a tapped reminder notification asks to open. */
    private var openTripId by mutableStateOf<Long?>(null)

    /** True when tapping the live started-trip or get-off notification asks to open the current active trip. */
    private var openActiveTrip by mutableStateOf(false)

    /** The tab an app shortcut asked for. */
    private var openTab by mutableStateOf<AppTab?>(null)

    /** The saved route a tap on the Next trip widget asks to plan. */
    private var openRouteId by mutableStateOf<Long?>(null)

    /** From and to, after a missed ride: "Other trips" on the notification. */
    private var openPlan by mutableStateOf<Pair<Station, Station>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only on a fresh start: after a rotation the same intent must not reopen the trip.
        if (savedInstanceState == null) {
            openTripId = intent.scheduledTripId()
            openActiveTrip = intent.shouldOpenActiveTrip()
            openTab = intent.requestedTab()
            openRouteId = intent.savedRouteId()
            openPlan = intent.requestedPlan()
        }
        enableEdgeToEdge()
        // The floating bar's own blur keeps the navigation area legible; no system scrim on top of it.
        window.isNavigationBarContrastEnforced = false
        val container = (application as NanartravelApplication).container

        setContent {
            val appearanceMode by container.settings.appearanceMode.collectAsStateWithLifecycle()
            val glassThemeStyle by container.settings.glassThemeStyle.collectAsStateWithLifecycle()
            val themeMode by container.settings.themeMode.collectAsStateWithLifecycle()
            val language by container.settings.language.collectAsStateWithLifecycle()

            CompositionLocalProvider(LocalAppStrings provides stringsFor(language)) {
                NanarDesignTheme(appearanceMode = appearanceMode, glassThemeStyle = glassThemeStyle) {
                    val isDark = NanarDesign.colors.isDark
                    val view = LocalView.current
                    if (!view.isInEditMode) {
                        SideEffect {
                            val window = (view.context as Activity).window
                            val controller = WindowCompat.getInsetsController(window, view)
                            controller.isAppearanceLightStatusBars = !isDark
                            controller.isAppearanceLightNavigationBars = !isDark
                        }
                    }

                    val onCycleTheme = remember(container) {
                        {
                            val next = when (container.settings.appearanceMode.value) {
                                AppearanceMode.DARK_AMOLED -> AppearanceMode.LIGHT
                                AppearanceMode.LIGHT -> AppearanceMode.SYSTEM
                                AppearanceMode.SYSTEM -> AppearanceMode.DARK_AMOLED
                            }
                            container.settings.setAppearanceModeAsync(next)
                        }
                    }
                    val onTripOpened = remember { { openTripId = null } }
                    val onActiveTripOpened = remember { { openActiveTrip = false } }
                    val onTabOpened = remember { { openTab = null } }
                    val onRouteOpened = remember { { openRouteId = null } }
                    val onPlanOpened = remember { { openPlan = null } }

                    NanartravelApp(
                        container = container,
                        themeMode = themeMode,
                        onCycleTheme = onCycleTheme,
                        openTripId = openTripId,
                        onTripOpened = onTripOpened,
                        openActiveTrip = openActiveTrip,
                        onActiveTripOpened = onActiveTripOpened,
                        openTab = openTab,
                        onTabOpened = onTabOpened,
                        openRouteId = openRouteId,
                        onRouteOpened = onRouteOpened,
                        openPlan = openPlan,
                        onPlanOpened = onPlanOpened,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openTripId = intent.scheduledTripId()
        openActiveTrip = intent.shouldOpenActiveTrip()
        openTab = intent.requestedTab()
        openRouteId = intent.savedRouteId()
        openPlan = intent.requestedPlan()
    }

    private fun Intent.requestedPlan(): Pair<Station, Station>? {
        val from = getStringExtra(EXTRA_PLAN_FROM)?.let(JourneyCodec::decodeStation) ?: return null
        val to = getStringExtra(EXTRA_PLAN_TO)?.let(JourneyCodec::decodeStation) ?: return null
        return from to to
    }

    private fun Intent.savedRouteId(): Long? =
        getLongExtra(EXTRA_SAVED_ROUTE_ID, -1L).takeIf { it >= 0 }

    private fun Intent.requestedTab(): AppTab? =
        getStringExtra(EXTRA_TAB)?.let { name -> AppTab.entries.firstOrNull { it.name == name } }

    companion object {
        /** An [AppTab] name: app shortcuts and the widgets open that tab. */
        const val EXTRA_TAB = "nl.nanartravel.app.extra.TAB"

        /** A saved route's id: the Next trip widget opens it in the Planner. */
        const val EXTRA_SAVED_ROUTE_ID = "nl.nanartravel.app.extra.SAVED_ROUTE_ID"

        /** Two stations as `JourneyCodec` writes them: the Planner opens on that route, leaving now. */
        const val EXTRA_PLAN_FROM = "nl.nanartravel.app.extra.PLAN_FROM"
        const val EXTRA_PLAN_TO = "nl.nanartravel.app.extra.PLAN_TO"

        /** True when a live trip or get-off notification asks to open the currently active trip sheet. */
        const val EXTRA_OPEN_ACTIVE_TRIP = "nl.nanartravel.app.extra.OPEN_ACTIVE_TRIP"
    }

    private fun Intent.shouldOpenActiveTrip(): Boolean =
        getBooleanExtra(EXTRA_OPEN_ACTIVE_TRIP, false)

    private fun Intent.scheduledTripId(): Long? =
        if (hasExtra(PlatformNotifier.EXTRA_SCHEDULED_TRIP_ID)) {
            getLongExtra(PlatformNotifier.EXTRA_SCHEDULED_TRIP_ID, -1)
        } else {
            null
        }
}
