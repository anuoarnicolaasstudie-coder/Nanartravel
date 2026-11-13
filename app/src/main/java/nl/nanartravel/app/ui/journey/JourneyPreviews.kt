package nl.nanartravel.app.ui.journey

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.design.LivingCanvas
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.kit.LiquidSheetScene
import nl.nanartravel.app.ui.liquid.liquefiable
import nl.nanartravel.app.ui.liquid.rememberLiquidState

private fun previewJourney(): Journey {
    val repo = MockTransitRepository()
    val time = LocalDateTime.of(2026, 11, 4, 8, 25)
    return JourneyPlanner(repo).plan("ut", "ehv", time, TimeMode.DEPART).first()
}

@Composable
private fun JourneyPreviewFrame(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val tabLiquid = rememberLiquidState()
    NanarDesignTheme(themeMode = themeMode) {
        LiquidSheetScene(activeTabLiquid = tabLiquid) {
            Box(Modifier.fillMaxSize().liquefiable(tabLiquid)) {
                LivingCanvas(Modifier.fillMaxSize()) {}
            }
            content()
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "JourneySheet Light")
@Composable
private fun JourneyDetailSheetLightPreview() {
    JourneyPreviewFrame(ThemeMode.LIGHT) {
        JourneyDetailSheet(journey = previewJourney(), onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "JourneySheet Dark")
@Composable
private fun JourneyDetailSheetDarkPreview() {
    JourneyPreviewFrame(ThemeMode.DARK) {
        JourneyDetailSheet(journey = previewJourney(), onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "JourneyMap Light")
@Composable
private fun JourneyMapPageLightPreview() {
    JourneyPreviewFrame(ThemeMode.LIGHT) {
        JourneyMapPage(journey = previewJourney(), initialLegIndex = 0, onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "JourneyMap Dark")
@Composable
private fun JourneyMapPageDarkPreview() {
    JourneyPreviewFrame(ThemeMode.DARK) {
        JourneyMapPage(journey = previewJourney(), initialLegIndex = 0, onDismiss = {})
    }
}
