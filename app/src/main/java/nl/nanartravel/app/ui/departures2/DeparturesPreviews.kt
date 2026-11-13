package nl.nanartravel.app.ui.departures2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.data.model.StationFacilities
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.departures.BoardMode
import nl.nanartravel.app.ui.departures.DeparturesUiState
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.i18n.DutchStrings
import nl.nanartravel.app.ui.i18n.LocalAppStrings
import nl.nanartravel.app.ui.kit.LiquidSheetScene
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.liquid.rememberLiquidState

private fun previewDeparturesState(disrupted: Boolean): DeparturesUiState {
    val repo = MockTransitRepository()
    val now = LocalDateTime.of(2026, 11, 13, 8, 25)
    val station = repo.boardStations.first()
    val list = repo.departures(station.id, now, limit = 12)
    val disruption = Disruption(
        id = "d-ut",
        type = DisruptionType.DISRUPTION,
        title = "Utrecht Centraal - Eindhoven Centraal: minder treinen",
        cause = "wisselstoring",
        impactedSection = "Utrecht Centraal - Geldermalsen",
        expectedDuration = "tot 11:30",
    )
    return DeparturesUiState(
        boardStations = repo.boardStations,
        allStations = repo.stations,
        selectedStation = station,
        boardMode = BoardMode.DEPARTURES,
        availableModes = setOf(TransitMode.INTERCITY, TransitMode.SPRINTER, TransitMode.BUS),
        liveClockText = "08:25",
        departures = list,
        platformChangeCount = list.count { it.platformChanged },
        delayedCount = list.count { it.delayMin > 0 && !it.cancelled },
        cancelledCount = list.count { it.cancelled },
        dataSource = if (disrupted) DataSourceStatus.OFFLINE else DataSourceStatus.LIVE_NS,
        activeDisruptions = if (disrupted) listOf(disruption) else emptyList(),
        allDisruptions = if (disrupted) listOf(disruption) else emptyList(),
    )
}

@Composable
private fun DeparturesPreviewFrame(themeMode: ThemeMode, disrupted: Boolean = false) {
    CompositionLocalProvider(LocalAppStrings provides DutchStrings) {
        NanarDesignTheme(themeMode = themeMode) {
            val tabLiquid = rememberLiquidState()
            LiquidSheetScene(activeTabLiquid = tabLiquid) {
                CompositionLocalProvider(LocalTabLiquid provides tabLiquid) {
                    DeparturesScreen2(
                        state = previewDeparturesState(disrupted),
                        themeMode = themeMode,
                        onCycleTheme = {},
                        onSelectStation = {},
                        onSelectModeFilter = {},
                        onRefresh = {},
                        loadStationFacilities = { StationFacilities(ovFietsBikes = 42, facilityNames = listOf("AH to go", "Kiosk")) },
                    )
                }
            }
        }
    }
}

@Preview(name = "Departures2 Light", widthDp = 390, heightDp = 844)
@Composable
fun DeparturesLightPreview() {
    DeparturesPreviewFrame(ThemeMode.LIGHT)
}

@Preview(name = "Departures2 Dark", widthDp = 390, heightDp = 844)
@Composable
fun DeparturesDarkPreview() {
    DeparturesPreviewFrame(ThemeMode.DARK)
}

@Preview(name = "Departures2 Disrupted Dark", widthDp = 390, heightDp = 844)
@Composable
fun DeparturesDisruptedDarkPreview() {
    DeparturesPreviewFrame(ThemeMode.DARK, disrupted = true)
}
