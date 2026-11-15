package nl.nanartravel.app.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.BuildConfig
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.groupedSquircle
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.currentThemeStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.kit.LiquidViewingLayout
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.kit.RowGroup
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.planner.PlaceSlot
import nl.nanartravel.app.ui.planner.StationPickerSheet
import nl.nanartravel.app.util.FieldTraces

/** Liquid One UI Settings screen ("Instellingen"). */
@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsScreen(
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    onCycleTheme: () -> Unit,
    glassThemeStyle: GlassThemeStyle = GlassThemeStyle.OBSIDIAN,
    onSelectGlassThemeStyle: (GlassThemeStyle) -> Unit = {},
    platformAlertsEnabled: Boolean,
    onSetPlatformAlerts: (Boolean) -> Unit,
    departureRemindersEnabled: Boolean,
    onSetDepartureReminders: (Boolean) -> Unit,
    disruptionWarningsEnabled: Boolean,
    onSetDisruptionWarnings: (Boolean) -> Unit,
    defaultWalkingSpeed: WalkingSpeed,
    onSetWalkingSpeed: (WalkingSpeed) -> Unit,
    modifier: Modifier = Modifier,
    homePlace: Station? = null,
    workPlace: Station? = null,
    extraPlaces: List<Station> = emptyList(),
    onClearHome: () -> Unit = {},
    onClearWork: () -> Unit = {},
    onAddExtraPlace: (Station) -> Unit = {},
    onUpdateExtraPlace: (Int, Station) -> Unit = { _, _ -> },
    onRemoveExtraPlace: (String) -> Unit = {},
    stations: List<Station> = emptyList(),
    searchResults: List<Station> = emptyList(),
    isSearchingStations: Boolean = false,
    onSearchStations: (String) -> Unit = {},
    currentLocationStation: Station? = null,
    onSetPlace: (PlaceSlot, Station) -> Unit = { _, _ -> },
    onUseCurrentLocationForPlace: (PlaceSlot) -> Unit = {},
    onUseCurrentLocationForExtraPlace: (Int?) -> Unit = {},
    lowPowerCommuteMode: Boolean = false,
    onSetLowPowerCommuteMode: (Boolean) -> Unit = {},
    glassIntensity: GlassIntensity = GlassIntensity.BALANCED,
    onSetGlassIntensity: (GlassIntensity) -> Unit = {},
    startAtCurrentLocation: Boolean = true,
    onSetStartAtCurrentLocation: (Boolean) -> Unit = {},
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val context = LocalContext.current
    val tabLiquid = LocalTabLiquid.current
    var editingPlaceSlot by rememberSaveable { mutableStateOf<PlaceSlot?>(null) }
    var editingExtraIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var addingExtraPlace by rememberSaveable { mutableStateOf(false) }
    var placeSheetOrigin by remember { mutableStateOf<Rect?>(null) }
    var pendingGpsSlot by remember { mutableStateOf<PlaceSlot?>(null) }
    var pendingGpsExtra by remember { mutableStateOf<Boolean>(false) }
    var pendingGpsExtraIndex by remember { mutableStateOf<Int?>(null) }

    val inPreview = LocalInspectionMode.current
    val requestLocationForPlace: (PlaceSlot) -> Unit = if (inPreview) {
        onUseCurrentLocationForPlace
    } else {
        val launcher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { _ ->
            pendingGpsSlot?.let(onUseCurrentLocationForPlace)
            pendingGpsSlot = null
        }
        val launch: (PlaceSlot) -> Unit = { slot ->
            pendingGpsSlot = slot
            launcher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
        launch
    }
    val requestLocationForExtra: (Int?) -> Unit = if (inPreview) {
        onUseCurrentLocationForExtraPlace
    } else {
        val launcher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { _ ->
            if (pendingGpsExtra) {
                onUseCurrentLocationForExtraPlace(pendingGpsExtraIndex)
                pendingGpsExtra = false
                pendingGpsExtraIndex = null
            }
        }
        val launch: (Int?) -> Unit = { index ->
            pendingGpsExtra = true
            pendingGpsExtraIndex = index
            launcher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
        launch
    }

    val backgroundLimited = rememberBackgroundLimited2()
    val crashReport = rememberCrashReport2()
    val traces = rememberTraces2()

    LiquidViewingLayout(
        title = s.settingsTitle,
        compactTitle = s.settingsTitle,
        modifier = modifier,
        itemSpacing = 6.dp,
        viewingFraction = 0.16f,
        minViewingHeight = 96.dp,
        tabLiquid = tabLiquid,
        viewingContent = {
            SettingsHero2(versionText = s.versionLabel(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
        },
    ) {
        item(key = "lang_header", contentType = "header") { SettingsSectionHeader2(s.languageSectionTitle) }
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

        item(key = "theme_header", contentType = "header") { SettingsSectionHeader2(s.themeSectionTitle) }
        item(key = "theme_card", contentType = "card") {
            LiquidCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)) {
                LiquidSegmented(
                    options = listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM),
                    selected = themeMode,
                    label = { s.label(it) },
                    onSelect = onSelectTheme,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = currentThemeStrings.glassThemeSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                ) {
                    items(GlassThemeStyle.entries.toTypedArray(), key = { it.name }) { style ->
                        GlassThemePill(
                            style = style,
                            isSelected = style == glassThemeStyle,
                            onClick = { onSelectGlassThemeStyle(style) },
                        )
                    }
                }
            }
        }

        item(key = "notif_header", contentType = "header") { SettingsSectionHeader2(s.notificationsSectionTitle) }
        item(key = "notif_card", contentType = "card") {
            RowGroup {
                SettingsToggleRow2(
                    title = s.platformAlertsTitle,
                    subtitle = if (platformAlertsEnabled) s.platformAlertsEnabledSub else s.platformAlertsDisabledSub,
                    checked = platformAlertsEnabled,
                    onCheckedChange = onSetPlatformAlerts,
                    index = 0,
                    count = 3,
                )
                SettingsToggleRow2(
                    title = s.reminderTitle,
                    subtitle = s.reminderSavesTripHint,
                    checked = departureRemindersEnabled,
                    onCheckedChange = onSetDepartureReminders,
                    index = 1,
                    count = 3,
                )
                SettingsToggleRow2(
                    title = s.disruptionWarningsTitle,
                    subtitle = s.disruptionWarningsSubtitle,
                    checked = disruptionWarningsEnabled,
                    onCheckedChange = onSetDisruptionWarnings,
                    index = 2,
                    count = 3,
                )
            }
        }

        if (backgroundLimited) {
            item(key = "background_limit", contentType = "card") { BackgroundLimitCard2() }
        }

        item(key = "places_header", contentType = "header") { SettingsSectionHeader2(s.placesSectionTitle) }
        item(key = "places_card", contentType = "card") {
            PlacesGroup2(
                home = homePlace,
                work = workPlace,
                extraPlaces = extraPlaces,
                onClearHome = onClearHome,
                onClearWork = onClearWork,
                onEditHome = { bounds -> placeSheetOrigin = bounds; editingPlaceSlot = PlaceSlot.HOME },
                onEditWork = { bounds -> placeSheetOrigin = bounds; editingPlaceSlot = PlaceSlot.WORK },
                onAddExtraPlace = { bounds -> placeSheetOrigin = bounds; addingExtraPlace = true },
                onEditExtraPlace = { idx, bounds -> placeSheetOrigin = bounds; editingExtraIndex = idx },
                onRemoveExtraPlace = onRemoveExtraPlace,
            )
        }

        item(key = "commute_header", contentType = "header") { SettingsSectionHeader2(s.commuteDefaultsSectionTitle) }
        item(key = "commute_card", contentType = "card") {
            RowGroup {
                LiquidCard(shape = groupedSquircle(0, 4)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingsIconDisc2(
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
                SettingsToggleRow2(
                    title = s.startAtLocationTitle,
                    subtitle = s.startAtLocationSubtitle,
                    checked = startAtCurrentLocation,
                    onCheckedChange = onSetStartAtCurrentLocation,
                    index = 1,
                    count = 4,
                    icon = Icons.Rounded.MyLocation,
                )
                SettingsToggleRow2(
                    title = s.effects.lowPowerTitle,
                    subtitle = s.effects.lowPowerSubtitle,
                    checked = lowPowerCommuteMode,
                    onCheckedChange = onSetLowPowerCommuteMode,
                    index = 2,
                    count = 4,
                    icon = Icons.Rounded.BatterySaver,
                )
                LiquidCard(shape = groupedSquircle(3, 4)) {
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
                    GlassIntensityPreviewTile2(intensity = glassIntensity, lowPower = lowPowerCommuteMode)
                }
            }
        }

        item(key = "about_header", contentType = "header") { SettingsSectionHeader2(s.aboutSectionTitle) }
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
                CrashReportCard2(text = report, onCleared = { crashReport.value = null })
            }
        }
        if (traces.value.isNotEmpty()) {
            item(key = "field_traces", contentType = "card") {
                TracesCard2(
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

    editingPlaceSlot?.let { slot ->
        val isHome = slot == PlaceSlot.HOME
        val currentPlace = if (isHome) homePlace else workPlace
        StationPickerSheet(
            title = if (isHome) s.setHome else s.setWork,
            stations = stations,
            searchResults = searchResults,
            isSearching = isSearchingStations,
            onSearchStations = onSearchStations,
            currentLocationStation = currentLocationStation,
            onUseCurrentLocation = {
                requestLocationForPlace(slot)
                editingPlaceSlot = null
            },
            autoFocusSearch = true,
            searchPlaceholder = if (isHome) s.searchHomePlaceholder else s.searchWorkPlaceholder,
            onClearSavedPlace = if (currentPlace != null) {
                {
                    if (isHome) onClearHome() else onClearWork()
                    editingPlaceSlot = null
                }
            } else {
                null
            },
            onSelect = { station ->
                onSetPlace(slot, station)
                editingPlaceSlot = null
            },
            onDismiss = { editingPlaceSlot = null },
            origin = placeSheetOrigin,
        )
    }

    if (addingExtraPlace || editingExtraIndex != null) {
        val editIndex = editingExtraIndex
        val editingPlace = editIndex?.let { extraPlaces.getOrNull(it) }
        StationPickerSheet(
            title = if (editingPlace != null) ls.editPlace else ls.addPlace,
            stations = stations,
            searchResults = searchResults,
            isSearching = isSearchingStations,
            onSearchStations = onSearchStations,
            currentLocationStation = currentLocationStation,
            onUseCurrentLocation = {
                requestLocationForExtra(editIndex)
                addingExtraPlace = false
                editingExtraIndex = null
            },
            autoFocusSearch = true,
            onClearSavedPlace = editingPlace?.let { place ->
                {
                    onRemoveExtraPlace(place.id)
                    addingExtraPlace = false
                    editingExtraIndex = null
                }
            },
            onSelect = { station ->
                if (editIndex != null) onUpdateExtraPlace(editIndex, station) else onAddExtraPlace(station)
                addingExtraPlace = false
                editingExtraIndex = null
            },
            onDismiss = {
                addingExtraPlace = false
                editingExtraIndex = null
            },
            origin = placeSheetOrigin,
        )
    }
}

@Composable
private fun SettingsHero2(versionText: String) {
    val c = NanarDesign.colors
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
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
