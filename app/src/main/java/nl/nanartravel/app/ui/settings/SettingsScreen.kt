package nl.nanartravel.app.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.BuildConfig
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.data.repository.RouteHistoryRetention
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarRadii
import nl.nanartravel.app.ui.design.UiDesignStyle
import nl.nanartravel.app.ui.design.nanarGroupedShape
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.currentThemeStrings
import nl.nanartravel.app.ui.i18n.history
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.tripLive
import nl.nanartravel.app.ui.i18n.updates
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.kit.LiquidSheetHost
import nl.nanartravel.app.ui.kit.LiquidViewingLayout
import nl.nanartravel.app.ui.kit.ListRow
import nl.nanartravel.app.ui.kit.LocalLiquidSheetHost
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.kit.RowGroup
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.morphSource
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarMotion
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.motion.tactile
import nl.nanartravel.app.ui.planner.PlaceSlot
import nl.nanartravel.app.ui.planner.StationPickerSheet
import nl.nanartravel.app.ui.updates.UpdateSummarySheet
import nl.nanartravel.app.util.FieldTraces

private val AppearanceModeOptions = listOf(AppearanceMode.DARK_AMOLED, AppearanceMode.LIGHT, AppearanceMode.SYSTEM)

@Stable
private class SettingsSheetState(
    editingPlaceSlot: PlaceSlot? = null,
    editingExtraIndex: Int? = null,
    addingExtraPlace: Boolean = false,
    showUpdateSummary: Boolean = false,
) {
    var editingPlaceSlot by mutableStateOf(editingPlaceSlot)
    var editingExtraIndex by mutableStateOf(editingExtraIndex)
    var addingExtraPlace by mutableStateOf(addingExtraPlace)
    var renamingPlace by mutableStateOf<Station?>(null)
    var showUpdateSummary by mutableStateOf(showUpdateSummary)
    var placeSheetOrigin: Rect? = null
    var placeSheetOriginKey: Any? = null
    var updateSheetOrigin: Rect? = null
    var updateSheetOriginKey: Any? = null
    var updateSheetCornerRadius: Dp = Dp.Unspecified

    fun editSlot(slot: PlaceSlot, origin: Rect?, host: LiquidSheetHost? = null) {
        val key = if (slot == PlaceSlot.HOME) "settings_place_home" else "settings_place_work"
        if (host?.reopenOrigin(key) == true) return
        placeSheetOrigin = origin
        placeSheetOriginKey = key
        editingPlaceSlot = slot
    }

    fun editExtra(index: Int, origin: Rect?, host: LiquidSheetHost? = null) {
        val key = "settings_place_extra_$index"
        if (host?.reopenOrigin(key) == true) return
        placeSheetOrigin = origin
        placeSheetOriginKey = key
        editingExtraIndex = index
    }

    fun addExtra(origin: Rect?, host: LiquidSheetHost? = null) {
        if (host?.reopenOrigin("settings_place_add") == true) return
        placeSheetOrigin = origin
        placeSheetOriginKey = "settings_place_add"
        addingExtraPlace = true
    }

    fun rename(place: Station, origin: Rect?, host: LiquidSheetHost? = null) {
        val key = "settings_rename_${place.id}"
        if (host?.reopenOrigin(key) == true) return
        placeSheetOrigin = origin
        placeSheetOriginKey = key
        renamingPlace = place
    }

    fun openUpdates(origin: Rect?, originKey: Any?, cornerRadius: Dp = Dp.Unspecified, host: LiquidSheetHost? = null) {
        if (originKey != null && host?.reopenOrigin(originKey) == true) return
        updateSheetOrigin = origin
        updateSheetOriginKey = originKey
        updateSheetCornerRadius = cornerRadius
        showUpdateSummary = true
    }

    companion object {
        val Saver = listSaver<SettingsSheetState, Any>(
            save = { listOf(it.editingPlaceSlot?.ordinal ?: -1, it.editingExtraIndex ?: -1, it.addingExtraPlace, it.showUpdateSummary) },
            restore = { saved ->
                val slotIdx = saved[0] as Int
                val extraIdx = saved[1] as Int
                SettingsSheetState(
                    editingPlaceSlot = PlaceSlot.entries.getOrNull(slotIdx),
                    editingExtraIndex = extraIdx.takeIf { it >= 0 },
                    addingExtraPlace = saved[2] as Boolean,
                    showUpdateSummary = saved[3] as Boolean,
                )
            },
        )
    }
}

/** Liquid One UI Settings screen ("Instellingen"). */
@Composable
fun SettingsScreen(
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    appearanceMode: AppearanceMode,
    onSelectAppearance: (AppearanceMode) -> Unit,
    glassThemeStyle: GlassThemeStyle = GlassThemeStyle.OBSIDIAN,
    onSelectGlassThemeStyle: (GlassThemeStyle) -> Unit = {},
    uiDesignStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS,
    onSelectUiDesignStyle: (UiDesignStyle) -> Unit = {},
    platformAlertsEnabled: Boolean,
    onSetPlatformAlerts: (Boolean) -> Unit,
    departureRemindersEnabled: Boolean,
    onSetDepartureReminders: (Boolean) -> Unit,
    disruptionWarningsEnabled: Boolean,
    onSetDisruptionWarnings: (Boolean) -> Unit,
    defaultWalkingSpeed: WalkingSpeed,
    onSetWalkingSpeed: (WalkingSpeed) -> Unit,
    modifier: Modifier = Modifier,
    alightingRemindersEnabled: Boolean = true,
    onSetAlightingReminders: (Boolean) -> Unit = {},
    homePlace: Station? = null,
    workPlace: Station? = null,
    extraPlaces: List<Station> = emptyList(),
    placeLabels: Map<String, String> = emptyMap(),
    onClearHome: () -> Unit = {},
    onClearWork: () -> Unit = {},
    onAddExtraPlace: (Station, String?) -> Unit = { _, _ -> },
    onUpdateExtraPlace: (Int, Station, String?) -> Unit = { _, _, _ -> },
    onRenamePlace: (String, String?) -> Unit = { _, _ -> },
    onRemoveExtraPlace: (String) -> Unit = {},
    stations: List<Station> = emptyList(),
    searchResults: List<Station> = emptyList(),
    isSearchingStations: Boolean = false,
    onSearchStations: (String) -> Unit = {},
    currentLocationStation: Station? = null,
    onSetPlace: (PlaceSlot, Station, String?) -> Unit = { _, _, _ -> },
    onUseCurrentLocationForPlace: (PlaceSlot, String?) -> Unit = { _, _ -> },
    onUseCurrentLocationForExtraPlace: (Int?, String?) -> Unit = { _, _ -> },
    lowPowerCommuteMode: Boolean = false,
    onSetLowPowerCommuteMode: (Boolean) -> Unit = {},
    glassIntensity: GlassIntensity = GlassIntensity.BALANCED,
    onSetGlassIntensity: (GlassIntensity) -> Unit = {},
    startAtCurrentLocation: Boolean = true,
    onSetStartAtCurrentLocation: (Boolean) -> Unit = {},
    routeHistoryRetention: RouteHistoryRetention = RouteHistoryRetention.ONE_MONTH,
    routeHistoryCount: Int = 0,
    onSetRouteHistoryRetention: (RouteHistoryRetention) -> Unit = {},
    onClearRouteHistory: () -> Unit = {},
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val context = LocalContext.current
    val tabLiquid = LocalTabLiquid.current
    val sheetHost = LocalLiquidSheetHost.current
    val sheets = rememberSaveable(saver = SettingsSheetState.Saver) { SettingsSheetState() }
    var pendingGpsSlot by remember { mutableStateOf<PlaceSlot?>(null) }
    var pendingGpsSlotName by remember { mutableStateOf<String?>(null) }
    var pendingGpsExtra by remember { mutableStateOf<Boolean>(false) }
    var pendingGpsExtraIndex by remember { mutableStateOf<Int?>(null) }
    var pendingGpsExtraName by remember { mutableStateOf<String?>(null) }

    val currentOnUseGpsPlace by rememberUpdatedState(onUseCurrentLocationForPlace)
    val currentOnUseGpsExtra by rememberUpdatedState(onUseCurrentLocationForExtraPlace)
    val inPreview = LocalInspectionMode.current
    val requestLocationForPlace: (PlaceSlot, String?) -> Unit = if (inPreview) {
        onUseCurrentLocationForPlace
    } else {
        val launcher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { _ ->
            pendingGpsSlot?.let { slot -> currentOnUseGpsPlace(slot, pendingGpsSlotName) }
            pendingGpsSlot = null
            pendingGpsSlotName = null
        }
        remember(launcher) {
            { slot: PlaceSlot, customName: String? ->
                pendingGpsSlot = slot
                pendingGpsSlotName = customName
                launcher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            }
        }
    }
    val requestLocationForExtra: (Int?, String?) -> Unit = if (inPreview) {
        onUseCurrentLocationForExtraPlace
    } else {
        val launcher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { _ ->
            if (pendingGpsExtra) {
                currentOnUseGpsExtra(pendingGpsExtraIndex, pendingGpsExtraName)
                pendingGpsExtra = false
                pendingGpsExtraIndex = null
                pendingGpsExtraName = null
            }
        }
        remember(launcher) {
            { index: Int?, customName: String? ->
                pendingGpsExtra = true
                pendingGpsExtraIndex = index
                pendingGpsExtraName = customName
                launcher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            }
        }
    }

    val backgroundLimited = rememberBackgroundLimited()
    val crashReport = rememberCrashReport()
    val traces = rememberTraces()

    LiquidViewingLayout(
        title = s.settingsTitle,
        compactTitle = s.settingsTitle,
        modifier = modifier,
        itemSpacing = 6.dp,
        viewingFraction = 0.16f,
        minViewingHeight = 96.dp,
        tabLiquid = tabLiquid,
        viewingContent = {
            SettingsHero(
                versionText = s.versionLabel(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                onClickVersion = remember(sheets, sheetHost) {
                    { bounds -> sheets.openUpdates(bounds, "settings_version_updates", host = sheetHost) }
                },
            )
        },
    ) {
        item(key = "lang_header", contentType = "header") { SettingsSectionHeader(s.languageSectionTitle) }
        item(key = "lang_card", contentType = "card") {
            LiquidCard {
                LiquidSegmented(
                    options = AppLanguage.entries,
                    selected = language,
                    label = { it.label },
                    onSelect = onSelectLanguage,
                )
            }
        }

        item(key = "theme_header", contentType = "header") { SettingsSectionHeader(s.themeSectionTitle) }
        item(key = "theme_card", contentType = "card") {
            LiquidCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)) {
                val themeStrings = currentThemeStrings
                val still = shouldSnapMotion()
                Text(
                    text = themeStrings.designStyleSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
                AnimatedContent(
                    targetState = uiDesignStyle,
                    transitionSpec = {
                        if (still) {
                            fadeIn(NanarSprings.calm(true)) togetherWith fadeOut(NanarSprings.calm(true))
                        } else {
                            (slideInVertically(NanarSprings.fluidMorph(uiDesignStyle)) { it / 3 } +
                                fadeIn(NanarSprings.calm(uiDesignStyle))) togetherWith
                                (slideOutVertically(NanarSprings.fluidMorph(uiDesignStyle)) { -it / 3 } +
                                    fadeOut(NanarSprings.calm(uiDesignStyle)))
                        }
                    },
                    label = "designStyleDescription",
                ) { style ->
                    Text(
                        text = themeStrings.designStyleDescription(style),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                LiquidSegmented(
                    options = UiDesignStyle.entries,
                    selected = uiDesignStyle,
                    label = { themeStrings.designStyleName(it) },
                    onSelect = onSelectUiDesignStyle,
                )
                Spacer(Modifier.height(14.dp))
                LiquidSegmented(
                    options = AppearanceModeOptions,
                    selected = appearanceMode,
                    label = { s.label(it) },
                    onSelect = onSelectAppearance,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = themeStrings.glassThemeSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
                AnimatedContent(
                    targetState = glassThemeStyle,
                    transitionSpec = {
                        if (still) {
                            fadeIn(NanarSprings.calm(true)) togetherWith fadeOut(NanarSprings.calm(true))
                        } else {
                            (slideInVertically(NanarSprings.fluidMorph(uiDesignStyle)) { it / 3 } +
                                fadeIn(NanarSprings.calm(uiDesignStyle))) togetherWith
                                (slideOutVertically(NanarSprings.fluidMorph(uiDesignStyle)) { -it / 3 } +
                                    fadeOut(NanarSprings.calm(uiDesignStyle)))
                        }
                    },
                    label = "themeDescription",
                ) { style ->
                    Text(
                        text = themeStrings.themeDescription(style),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                val themeRowState = rememberLazyListState()
                var initialScrollDone by remember { mutableStateOf(false) }
                LaunchedEffect(glassThemeStyle) {
                    val idx = GlassThemeStyle.entries.indexOf(glassThemeStyle)
                    if (idx >= 0) {
                        if (!initialScrollDone) {
                            if (idx > 0) themeRowState.scrollToItem(idx)
                        } else {
                            val layout = themeRowState.layoutInfo
                            val visible = layout.visibleItemsInfo.firstOrNull { it.index == idx }
                            val fullyVisible = visible != null &&
                                visible.offset >= 0 &&
                                visible.offset + visible.size <= layout.viewportEndOffset
                            if (!fullyVisible) {
                                if (still) themeRowState.scrollToItem(idx) else themeRowState.animateScrollToItem(idx)
                            }
                        }
                    }
                    initialScrollDone = true
                }
                LazyRow(
                    state = themeRowState,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                ) {
                    items(GlassThemeStyle.entries, key = { it.name }) { style ->
                        GlassThemePill(
                            style = style,
                            isSelected = style == glassThemeStyle,
                            onClick = { onSelectGlassThemeStyle(style) },
                        )
                    }
                }
            }
        }

        item(key = "notif_header", contentType = "header") { SettingsSectionHeader(s.notificationsSectionTitle) }
        item(key = "notif_card", contentType = "card") {
            RowGroup {
                SettingsToggleRow(
                    title = s.platformAlertsTitle,
                    subtitle = if (platformAlertsEnabled) s.platformAlertsEnabledSub else s.platformAlertsDisabledSub,
                    checked = platformAlertsEnabled,
                    onCheckedChange = onSetPlatformAlerts,
                    index = 0,
                    count = 4,
                )
                SettingsToggleRow(
                    title = s.reminderTitle,
                    subtitle = s.reminderSavesTripHint,
                    checked = departureRemindersEnabled,
                    onCheckedChange = onSetDepartureReminders,
                    index = 1,
                    count = 4,
                )
                SettingsToggleRow(
                    title = s.tripLive.alightingRemindersTitle,
                    subtitle = s.tripLive.alightingRemindersSubtitle,
                    checked = alightingRemindersEnabled,
                    onCheckedChange = onSetAlightingReminders,
                    index = 2,
                    count = 4,
                )
                SettingsToggleRow(
                    title = s.disruptionWarningsTitle,
                    subtitle = s.disruptionWarningsSubtitle,
                    checked = disruptionWarningsEnabled,
                    onCheckedChange = onSetDisruptionWarnings,
                    index = 3,
                    count = 4,
                )
            }
        }

        if (backgroundLimited) {
            item(key = "background_limit", contentType = "card") { BackgroundLimitCard() }
        }

        item(key = "places_header", contentType = "header") { SettingsSectionHeader(s.placesSectionTitle) }
        item(key = "places_card", contentType = "card") {
            PlacesGroup(
                home = homePlace,
                work = workPlace,
                extraPlaces = extraPlaces,
                placeLabels = placeLabels,
                onClearHome = onClearHome,
                onClearWork = onClearWork,
                onEditHome = remember(sheets, sheetHost) { { bounds -> sheets.editSlot(PlaceSlot.HOME, bounds, sheetHost) } },
                onEditWork = remember(sheets, sheetHost) { { bounds -> sheets.editSlot(PlaceSlot.WORK, bounds, sheetHost) } },
                onAddExtraPlace = remember(sheets, sheetHost) { { bounds -> sheets.addExtra(bounds, sheetHost) } },
                onEditExtraPlace = remember(sheets, sheetHost) { { idx, bounds -> sheets.editExtra(idx, bounds, sheetHost) } },
                onRenamePlace = remember(sheets, sheetHost) { { place, bounds -> sheets.rename(place, bounds, sheetHost) } },
                onRemoveExtraPlace = onRemoveExtraPlace,
            )
        }

        item(key = "history_header", contentType = "header") { SettingsSectionHeader(s.history.settingsTitle) }
        item(key = "history_card", contentType = "card") {
            RouteHistorySettingsCard(
                retention = routeHistoryRetention,
                count = routeHistoryCount,
                onSetRetention = onSetRouteHistoryRetention,
                onClearHistory = onClearRouteHistory,
            )
        }

        item(key = "commute_header", contentType = "header") { SettingsSectionHeader(s.commuteDefaultsSectionTitle) }
        item(key = "commute_card", contentType = "card") {
            RowGroup {
                LiquidCard(shape = nanarGroupedShape(0, 4)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingsIconDisc(
                            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                            tint = c.signal,
                            container = c.signalContainer,
                        )
                        Text(
                            text = s.defaultWalkingSpeedLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    LiquidSegmented(
                        options = WalkingSpeed.entries,
                        selected = defaultWalkingSpeed,
                        label = { s.label(it) },
                        onSelect = onSetWalkingSpeed,
                    )
                }
                SettingsToggleRow(
                    title = s.startAtLocationTitle,
                    subtitle = s.startAtLocationSubtitle,
                    checked = startAtCurrentLocation,
                    onCheckedChange = onSetStartAtCurrentLocation,
                    index = 1,
                    count = 4,
                    icon = Icons.Rounded.MyLocation,
                )
                SettingsToggleRow(
                    title = s.effects.lowPowerTitle,
                    subtitle = s.effects.lowPowerSubtitle,
                    checked = lowPowerCommuteMode,
                    onCheckedChange = onSetLowPowerCommuteMode,
                    index = 2,
                    count = 4,
                    icon = Icons.Rounded.BatterySaver,
                )
                LiquidCard(shape = nanarGroupedShape(3, 4)) {
                    Text(text = s.effects.glassTitle, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text(
                        text = s.effects.glassSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    LiquidSegmented(
                        options = GlassIntensity.entries,
                        selected = glassIntensity,
                        label = {
                            when (it) {
                                GlassIntensity.CLEAR -> s.effects.glassClear
                                GlassIntensity.BALANCED -> s.effects.glassBalanced
                                GlassIntensity.FROSTED -> s.effects.glassFrosted
                            }
                        },
                        onSelect = onSetGlassIntensity,
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassIntensityPreviewTile(
                        intensity = glassIntensity,
                        lowPower = lowPowerCommuteMode || LocalNanarPowerState.current.isLowPowerEffective,
                    )
                }
            }
        }

        item(key = "about_header", contentType = "header") { SettingsSectionHeader(s.aboutSectionTitle) }
        item(key = "updates_row", contentType = "card") {
            val rowBounds = remember { BoundsCapture() }
            ListRow(
                title = s.updates.settingsRowTitle,
                subtitle = s.updates.settingsRowSubtitle(BuildConfig.VERSION_NAME),
                modifier = Modifier.captureBounds(rowBounds).morphSource("settings_row_updates"),
                leading = { SettingsIconDisc(Icons.Rounded.AutoAwesome, tint = c.signal, container = c.signalContainer) },
                trailing = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                },
                onClick = remember(sheets, sheetHost, rowBounds) {
                    { sheets.openUpdates(rowBounds.boundsInRoot(), "settings_row_updates", NanarRadii.Card, sheetHost) }
                },
            )
        }
        item(key = "about_card", contentType = "card") {
            val uriHandler = LocalUriHandler.current
            LiquidCard {
                Text(s.dataSourcesBody, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                LiquidButton(
                    text = s.transitousSourcesLink,
                    onClick = { uriHandler.openUri("https://transitous.org/sources/") },
                    style = LiquidButtonStyle.Glass,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LiquidButton(
                    text = s.openStreetMapLink,
                    onClick = { uriHandler.openUri("https://www.openstreetmap.org/copyright") },
                    style = LiquidButtonStyle.Glass,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        crashReport.value?.let { report ->
            item(key = "crash_report", contentType = "card") {
                CrashReportCard(text = report, onCleared = { crashReport.value = null })
            }
        }
        if (traces.value.isNotEmpty()) {
            item(key = "field_traces", contentType = "card") {
                TracesCard(
                    count = traces.value.size,
                    onShare = { FieldTraces.share(context, ls.tracesShare) },
                    onClear = {
                        FieldTraces.clear(context)
                        traces.value = emptyList()
                    },
                )
            }
        }
    }

    SettingsSheetsHost(
        sheets = sheets,
        homePlace = homePlace,
        workPlace = workPlace,
        extraPlaces = extraPlaces,
        placeLabels = placeLabels,
        stations = stations,
        searchResults = searchResults,
        isSearchingStations = isSearchingStations,
        onSearchStations = onSearchStations,
        currentLocationStation = currentLocationStation,
        onClearHome = onClearHome,
        onClearWork = onClearWork,
        onAddExtraPlace = onAddExtraPlace,
        onUpdateExtraPlace = onUpdateExtraPlace,
        onRenamePlace = onRenamePlace,
        onRemoveExtraPlace = onRemoveExtraPlace,
        onSetPlace = onSetPlace,
        requestLocationForPlace = requestLocationForPlace,
        requestLocationForExtra = requestLocationForExtra,
    )
}

@Composable
private fun SettingsSheetsHost(
    sheets: SettingsSheetState,
    homePlace: Station?,
    workPlace: Station?,
    extraPlaces: List<Station>,
    placeLabels: Map<String, String>,
    stations: List<Station>,
    searchResults: List<Station>,
    isSearchingStations: Boolean,
    onSearchStations: (String) -> Unit,
    currentLocationStation: Station?,
    onClearHome: () -> Unit,
    onClearWork: () -> Unit,
    onAddExtraPlace: (Station, String?) -> Unit,
    onUpdateExtraPlace: (Int, Station, String?) -> Unit,
    onRenamePlace: (String, String?) -> Unit,
    onRemoveExtraPlace: (String) -> Unit,
    onSetPlace: (PlaceSlot, Station, String?) -> Unit,
    requestLocationForPlace: (PlaceSlot, String?) -> Unit,
    requestLocationForExtra: (Int?, String?) -> Unit,
) {
    val s = currentStrings
    val ls = currentLiquidStrings
    sheets.editingPlaceSlot?.let { slot ->
        key(slot) {
            val isHome = slot == PlaceSlot.HOME
            val currentPlace = if (isHome) homePlace else workPlace
            val closeSlot = { if (sheets.editingPlaceSlot == slot) sheets.editingPlaceSlot = null }
            StationPickerSheet(
                title = if (isHome) s.setHome else s.setWork,
                stations = stations,
                searchResults = searchResults,
                isSearching = isSearchingStations,
                onSearchStations = onSearchStations,
                currentLocationStation = currentLocationStation,
                enablePlaceNameInput = true,
                initialPlaceName = currentPlace?.let { placeLabels[it.id].orEmpty() }.orEmpty(),
                onUseCurrentLocationWithName = { customName -> requestLocationForPlace(slot, customName); closeSlot() },
                onSavePlaceNameOnly = currentPlace?.let { place -> { customName -> onRenamePlace(place.id, customName); closeSlot() } },
                autoFocusSearch = true,
                searchPlaceholder = if (isHome) s.searchHomePlaceholder else s.searchWorkPlaceholder,
                onClearSavedPlace = if (currentPlace != null) {
                    { if (isHome) onClearHome() else onClearWork(); closeSlot() }
                } else {
                    null
                },
                onSelect = { station -> onSetPlace(slot, station, null); closeSlot() },
                onSelectWithPlaceName = { station, customName -> onSetPlace(slot, station, customName); closeSlot() },
                onDismiss = closeSlot,
                origin = sheets.placeSheetOrigin,
                originKey = sheets.placeSheetOriginKey,
                originCornerRadius = NanarRadii.Card,
                sourceHandoff = false,
            )
        }
    }

    if (sheets.addingExtraPlace || sheets.editingExtraIndex != null) {
        val editIndex = sheets.editingExtraIndex
        val extraKey = editIndex ?: -1
        key(extraKey) {
            val editingPlace = editIndex?.let { extraPlaces.getOrNull(it) }
            val closeExtra = {
                if (editIndex != null) {
                    if (sheets.editingExtraIndex == editIndex) sheets.editingExtraIndex = null
                } else {
                    sheets.addingExtraPlace = false
                }
            }
            StationPickerSheet(
                title = if (editingPlace != null) ls.editPlace else ls.addPlace,
                stations = stations,
                searchResults = searchResults,
                isSearching = isSearchingStations,
                onSearchStations = onSearchStations,
                currentLocationStation = currentLocationStation,
                enablePlaceNameInput = true,
                initialPlaceName = editingPlace?.let { placeLabels[it.id].orEmpty() }.orEmpty(),
                onUseCurrentLocationWithName = { customName -> requestLocationForExtra(editIndex, customName); closeExtra() },
                onSavePlaceNameOnly = editingPlace?.let { place -> { customName -> onRenamePlace(place.id, customName); closeExtra() } },
                autoFocusSearch = true,
                onClearSavedPlace = editingPlace?.let { place -> { onRemoveExtraPlace(place.id); closeExtra() } },
                onSelect = { station ->
                    if (editIndex != null) onUpdateExtraPlace(editIndex, station, null) else onAddExtraPlace(station, null)
                    closeExtra()
                },
                onSelectWithPlaceName = { station, customName ->
                    if (editIndex != null) onUpdateExtraPlace(editIndex, station, customName) else onAddExtraPlace(station, customName)
                    closeExtra()
                },
                onDismiss = closeExtra,
                origin = sheets.placeSheetOrigin,
                originKey = sheets.placeSheetOriginKey,
                originCornerRadius = NanarRadii.Card,
                sourceHandoff = false,
            )
        }
    }

    sheets.renamingPlace?.let { place ->
        key(place.id) {
            RenamePlaceSheet(
                place = place,
                currentLabel = placeLabels[place.id].orEmpty(),
                onSave = { customName ->
                    onRenamePlace(place.id, customName)
                    if (sheets.renamingPlace?.id == place.id) sheets.renamingPlace = null
                },
                onDismiss = { if (sheets.renamingPlace?.id == place.id) sheets.renamingPlace = null },
                origin = sheets.placeSheetOrigin,
                originKey = sheets.placeSheetOriginKey,
            )
        }
    }

    if (sheets.showUpdateSummary) {
        UpdateSummarySheet(
            lastSeenVersionCode = 0,
            currentVersionCode = BuildConfig.VERSION_CODE,
            onDismiss = { sheets.showUpdateSummary = false },
            origin = sheets.updateSheetOrigin,
            originKey = sheets.updateSheetOriginKey,
            originCornerRadius = sheets.updateSheetCornerRadius,
        )
    }
}

@Composable
private fun SettingsHero(
    versionText: String,
    onClickVersion: (Rect?) -> Unit = {},
) {
    val c = NanarDesign.colors
    val versionBounds = remember { BoundsCapture() }
    val versionInteraction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .captureBounds(versionBounds)
                .morphSource("settings_version_updates")
                .tactile(versionInteraction, TactileSize.Control, NanarHaptic.Press)
                .clip(Capsule)
                .clickable(
                    interactionSource = versionInteraction,
                    indication = null,
                    role = Role.Button,
                ) { onClickVersion(versionBounds.boundsInRoot()) }
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.Settings, contentDescription = null, tint = c.signal, modifier = Modifier.size(15.dp))
            Text(text = versionText, style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        }
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = c.textPrimary,
        )
    }
}
