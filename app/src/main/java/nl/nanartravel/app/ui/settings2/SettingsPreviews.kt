package nl.nanartravel.app.ui.settings2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.Preview
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.glass.GlassIntensity
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.DutchStrings
import nl.nanartravel.app.ui.i18n.LocalAppStrings
import nl.nanartravel.app.ui.kit.LiquidSheetScene
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.liquid.rememberLiquidState

@Composable
private fun SettingsPreviewFrame(themeMode: ThemeMode, glassIntensity: GlassIntensity = GlassIntensity.BALANCED) {
    CompositionLocalProvider(LocalAppStrings provides DutchStrings) {
        NanarDesignTheme(themeMode = themeMode) {
            val tabLiquid = rememberLiquidState()
            LiquidSheetScene(activeTabLiquid = tabLiquid) {
                CompositionLocalProvider(LocalTabLiquid provides tabLiquid) {
                    SettingsScreen2(
                        language = AppLanguage.NL,
                        onSelectLanguage = {},
                        themeMode = themeMode,
                        onSelectTheme = {},
                        onCycleTheme = {},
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

@Preview(name = "Settings2 Light", widthDp = 390, heightDp = 844)
@Composable
fun SettingsLightPreview() {
    SettingsPreviewFrame(ThemeMode.LIGHT, GlassIntensity.CLEAR)
}

@Preview(name = "Settings2 Dark", widthDp = 390, heightDp = 844)
@Composable
fun SettingsDarkPreview() {
    SettingsPreviewFrame(ThemeMode.DARK, GlassIntensity.BALANCED)
}
