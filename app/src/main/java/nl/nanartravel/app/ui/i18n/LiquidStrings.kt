package nl.nanartravel.app.ui.i18n

import androidx.compose.runtime.Composable

/**
 * Copy introduced for Nanartravel 1.0 Liquid One UI (`ui/kit`, `ui/shell`, `ui/settings2`).
 * Kept in its own class because [AppStrings] is at the JVM 255-parameter `copy` limit.
 */
data class LiquidStrings(
    val navTabBarDesc: String,
    val dockExpand: String,
    val dockCollapse: String,
    val refreshPull: String,
    val refreshRelease: String,
    val refreshing: String,
    val snackbarDismiss: String,
    val sheetClose: String,
    val sheetHandleDesc: String,
    val tracesTitle: (Int) -> String,
    val tracesSubtitle: String,
    val tracesShare: String,
    val tracesClear: String,
)

private val DutchLiquidStrings = LiquidStrings(
    navTabBarDesc = "Navigatiebalk",
    dockExpand = "Zoekpaneel uitvouwen",
    dockCollapse = "Zoekpaneel inklappen",
    refreshPull = "Trek om te vernieuwen",
    refreshRelease = "Laat los om te vernieuwen",
    refreshing = "Bezig met vernieuwen…",
    snackbarDismiss = "Sluiten",
    sheetClose = "Sluiten",
    sheetHandleDesc = "Venster verslepen",
    tracesTitle = { "Prestatietraces ($it)" },
    tracesSubtitle = "Opgeslagen op dit apparaat tot je ze deelt",
    tracesShare = "Delen",
    tracesClear = "Wissen",
)

private val EnglishLiquidStrings = LiquidStrings(
    navTabBarDesc = "Navigation bar",
    dockExpand = "Expand search dock",
    dockCollapse = "Collapse search dock",
    refreshPull = "Pull to refresh",
    refreshRelease = "Release to refresh",
    refreshing = "Refreshing…",
    snackbarDismiss = "Dismiss",
    sheetClose = "Close",
    sheetHandleDesc = "Drag sheet",
    tracesTitle = { "Performance traces ($it)" },
    tracesSubtitle = "Stored on this device until you share them",
    tracesShare = "Share",
    tracesClear = "Clear",
)

val AppStrings.liquid: LiquidStrings
    get() = if (language == AppLanguage.EN) EnglishLiquidStrings else DutchLiquidStrings

val currentLiquidStrings: LiquidStrings
    @Composable get() = currentStrings.liquid
