package nl.nanartravel.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.Preview
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.DutchStrings
import nl.nanartravel.app.ui.i18n.LocalAppStrings
import nl.nanartravel.app.ui.kit.LiquidSheetScene
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.liquid.rememberLiquidState

@Composable
private fun SettingsPreviewFrame(appearanceMode: AppearanceMode, glassIntensity: GlassIntensity = GlassIntensity.BALANCED) {
    CompositionLocalProvider(LocalAppStrings provides DutchStrings) {
        NanarDesignTheme(appearanceMode = appearanceMode) {
            val tabLiquid = rememberLiquidState()
            LiquidSheetScene(activeTabLiquid = tabLiquid) {
                CompositionLocalProvider(LocalTabLiquid provides tabLiquid) {
                    SettingsScreen(
                        language = AppLanguage.NL,
                        onSelectLanguage = {},
                        appearanceMode = appearanceMode,
                        onSelectAppearance = {},
                        platformAlertsEnabled = true,
                        onSetPlatformAlerts = {},
                        departureRemindersEnabled = true,
                        onSetDepartureReminders = {},
                        disruptionWarningsEnabled = true,
                        onSetDisruptionWarnings = {},
                        defaultWalkingSpeed = WalkingSpeed.NORMAL,
                        onSetWalkingSpeed = {},
                        homePlace = Station("ut", "Utrecht Centraal", "Utrecht CS"),
                        workPlace = Station("asd", "Amsterdam Centraal", "Amsterdam CS"),
                        glassIntensity = glassIntensity,
                    )
                }
            }
        }
    }
}

@Preview(name = "Settings Light", widthDp = 390, heightDp = 844)
@Composable
fun SettingsLightPreview() {
    SettingsPreviewFrame(AppearanceMode.LIGHT, GlassIntensity.CLEAR)
}

@Preview(name = "Settings Dark", widthDp = 390, heightDp = 844)
@Composable
fun SettingsDarkPreview() {
    SettingsPreviewFrame(AppearanceMode.DARK_AMOLED, GlassIntensity.BALANCED)
}
