package nl.nanartravel.app.ui

import androidx.compose.runtime.Composable
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.shell.AppShell
import nl.nanartravel.app.ui.shell.AppTab
import nl.nanartravel.app.data.repository.AppearanceMode

/** Thin entry point forwarding into [AppShell] under `ui/shell/`. */
@Composable
fun NanartravelApp(
    container: AppContainer,
    appearanceMode: AppearanceMode,
    openTripId: Long? = null,
    onTripOpened: () -> Unit = {},
    openActiveTrip: Boolean = false,
    onActiveTripOpened: () -> Unit = {},
    openTab: AppTab? = null,
    onTabOpened: () -> Unit = {},
    openRouteId: Long? = null,
    onRouteOpened: () -> Unit = {},
    openPlan: Pair<Station, Station>? = null,
    onPlanOpened: () -> Unit = {},
    openBoardStation: Station? = null,
    onBoardStationOpened: () -> Unit = {},
) {
    AppShell(
        container = container,
        appearanceMode = appearanceMode,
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
        openBoardStation = openBoardStation,
        onBoardStationOpened = onBoardStationOpened,
    )
}
