package nl.nanartravel.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Settings
import nl.nanartravel.app.BuildConfig
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.components.IconDisc
import nl.nanartravel.app.ui.components.OneUiButton
import nl.nanartravel.app.ui.components.OneUiButtonStyle
import nl.nanartravel.app.ui.components.OneUiHero
import nl.nanartravel.app.ui.components.OneUiSectionHeader
import nl.nanartravel.app.ui.components.OneUiSegmentedControl
import nl.nanartravel.app.ui.components.OneUiSwitch
import nl.nanartravel.app.ui.components.OneUiViewingInteractionLayout
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.planner.PlaceSlot
import nl.nanartravel.app.ui.theme.Nanar

/**
 * Dedicated One UI 9 Settings screen ("Instellingen") with instant NL/EN localization switch,
 * AMOLED Dark / Light / System theme selector, notification master switches, and default walking speed.
 */
@Composable
fun SettingsScreen(
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    onCycleTheme: () -> Unit,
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
    onClearHome: () -> Unit = {},
    onClearWork: () -> Unit = {},
    stations: List<Station> = emptyList(),
    searchResults: List<Station> = emptyList(),
    isSearchingStations: Boolean = false,
    onSearchStations: (String) -> Unit = {},
    currentLocationStation: Station? = null,
    onSetPlace: (PlaceSlot, Station) -> Unit = { _, _ -> },
    onUseCurrentLocationForPlace: (PlaceSlot) -> Unit = {},
    lowPowerCommuteMode: Boolean = false,
    onSetLowPowerCommuteMode: (Boolean) -> Unit = {},
    glassIntensity: nl.nanartravel.app.ui.glass.GlassIntensity = nl.nanartravel.app.ui.glass.GlassIntensity.BALANCED,
    onSetGlassIntensity: (nl.nanartravel.app.ui.glass.GlassIntensity) -> Unit = {},
    startAtCurrentLocation: Boolean = true,
    onSetStartAtCurrentLocation: (Boolean) -> Unit = {},
) {
    val c = Nanar.colors
    val s = currentStrings
    var editingPlaceSlot by rememberSaveable { mutableStateOf<PlaceSlot?>(null) }
    var pendingGpsSlot by remember { mutableStateOf<PlaceSlot?>(null) }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        pendingGpsSlot?.let(onUseCurrentLocationForPlace)
        pendingGpsSlot = null
    }

    val backgroundLimited = rememberBackgroundLimited()
    val crashReport = rememberCrashReport()

    OneUiViewingInteractionLayout(
        title = s.settingsTitle,
        compactTitle = s.settingsTitle,
        themeMode = themeMode,
        onCycleTheme = onCycleTheme,
        modifier = modifier,
        viewingFraction = 0.16f,
        minViewingHeight = 96.dp,
        viewingContent = {
            OneUiHero(
                eyebrow = s.versionLabel(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                eyebrowIcon = Icons.Rounded.Settings,
                eyebrowIconTint = c.accent,
                // The app's name: the bar above already says "Settings".
                title = androidx.compose.ui.res.stringResource(nl.nanartravel.app.R.string.app_name),
            )
        },
    ) {
        item(key = "lang_header", contentType = "header") {
            OneUiSectionHeader(title = s.languageSectionTitle)
        }
        item(key = "lang_card", contentType = "card") {
            // The section header already names it, so the card holds only the choice.
            SquircleCard {
                OneUiSegmentedControl(
                    options = AppLanguage.entries,
                    selected = language,
                    label = { it.label },
                    onSelect = onSelectLanguage,
                )
            }
        }

        item(key = "theme_header", contentType = "header") {
            OneUiSectionHeader(title = s.themeSectionTitle)
        }
        item(key = "theme_card", contentType = "card") {
            SquircleCard {
                OneUiSegmentedControl(
                    options = listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM),
                    selected = themeMode,
                    label = { s.label(it) },
                    onSelect = onSelectTheme,
                )
            }
        }

        item(key = "notif_header", contentType = "header") {
            OneUiSectionHeader(title = s.notificationsSectionTitle)
        }
        item(key = "notif_card", contentType = "card") {
            SquircleCard {
                SettingsToggleRow(
                    title = s.platformAlertsTitle,
                    subtitle = if (platformAlertsEnabled) s.platformAlertsEnabledSub else s.platformAlertsDisabledSub,
                    checked = platformAlertsEnabled,
                    onCheckedChange = onSetPlatformAlerts,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.divider, thickness = 1.dp)
                SettingsToggleRow(
                    title = s.reminderTitle,
                    subtitle = s.reminderSavesTripHint,
                    checked = departureRemindersEnabled,
                    onCheckedChange = onSetDepartureReminders,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.divider, thickness = 1.dp)
                SettingsToggleRow(
                    title = s.disruptionWarningsTitle,
                    subtitle = s.disruptionWarningsSubtitle,
                    checked = disruptionWarningsEnabled,
                    onCheckedChange = onSetDisruptionWarnings,
                )
            }
        }

        // The phone may pause the app, which makes the alerts above unreliable.
        if (backgroundLimited) {
            item(key = "background_limit", contentType = "card") {
                BackgroundLimitCard()
            }
        }

        item(key = "places_header", contentType = "header") {
            OneUiSectionHeader(title = s.placesSectionTitle)
        }
        item(key = "places_card", contentType = "card") {
            PlacesCard(
                home = homePlace,
                work = workPlace,
                onClearHome = onClearHome,
                onClearWork = onClearWork,
                onEditHome = { editingPlaceSlot = PlaceSlot.HOME },
                onEditWork = { editingPlaceSlot = PlaceSlot.WORK },
            )
        }

        item(key = "commute_header", contentType = "header") {
            OneUiSectionHeader(title = s.commuteDefaultsSectionTitle)
        }
        item(key = "commute_card", contentType = "card") {
            SquircleCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconDisc(icon = Icons.AutoMirrored.Rounded.DirectionsWalk, tint = c.accent, container = c.accentContainer)
                    Text(
                        text = s.defaultWalkingSpeedLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = c.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                OneUiSegmentedControl(
                    options = WalkingSpeed.entries,
                    selected = defaultWalkingSpeed,
                    label = { s.label(it) },
                    onSelect = onSetWalkingSpeed,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.divider, thickness = 1.dp)
                SettingsToggleRow(
                    title = s.startAtLocationTitle,
                    subtitle = s.startAtLocationSubtitle,
                    checked = startAtCurrentLocation,
                    onCheckedChange = onSetStartAtCurrentLocation,
                    icon = Icons.Rounded.MyLocation,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.divider, thickness = 1.dp)
                SettingsToggleRow(
                    title = s.effects.lowPowerTitle,
                    subtitle = s.effects.lowPowerSubtitle,
                    checked = lowPowerCommuteMode,
                    onCheckedChange = onSetLowPowerCommuteMode,
                    icon = Icons.Rounded.BatterySaver,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.divider, thickness = 1.dp)
                Text(text = s.effects.glassTitle, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(
                    text = s.effects.glassSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                nl.nanartravel.app.ui.components.OneUiSegmentedControl(
                    options = nl.nanartravel.app.ui.glass.GlassIntensity.entries,
                    selected = glassIntensity,
                    label = {
                        when (it) {
                            nl.nanartravel.app.ui.glass.GlassIntensity.CLEAR -> s.effects.glassClear
                            nl.nanartravel.app.ui.glass.GlassIntensity.BALANCED -> s.effects.glassBalanced
                            nl.nanartravel.app.ui.glass.GlassIntensity.FROSTED -> s.effects.glassFrosted
                        }
                    },
                    onSelect = onSetGlassIntensity,
                )
            }
        }

        item(key = "about_header", contentType = "header") {
            OneUiSectionHeader(title = s.aboutSectionTitle)
        }
        item(key = "about_card", contentType = "card") {
            val uriHandler = LocalUriHandler.current
            SquircleCard {
                Text(s.dataSourcesBody, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                OneUiButton(
                    text = s.transitousSourcesLink,
                    onClick = { uriHandler.openUri("https://transitous.org/sources/") },
                    style = OneUiButtonStyle.Tonal,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OneUiButton(
                    text = s.openStreetMapLink,
                    onClick = { uriHandler.openUri("https://www.openstreetmap.org/copyright") },
                    style = OneUiButtonStyle.Tonal,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        crashReport.value?.let { report ->
            item(key = "crash_report", contentType = "card") {
                CrashReportCard(text = report, onCleared = { crashReport.value = null })
            }
        }
    }

    editingPlaceSlot?.let { slot ->
        PlacePickerBottomSheet(
            slot = slot,
            currentPlace = if (slot == PlaceSlot.HOME) homePlace else workPlace,
            stations = stations,
            searchResults = searchResults,
            isSearching = isSearchingStations,
            onSearchStations = onSearchStations,
            currentLocationStation = currentLocationStation,
            onUseCurrentLocation = {
                pendingGpsSlot = slot
                locationPermissionLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
                editingPlaceSlot = null
            },
            onSelectPlace = { station ->
                onSetPlace(slot, station)
                editingPlaceSlot = null
            },
            onClearPlace = {
                if (slot == PlaceSlot.HOME) onClearHome() else onClearWork()
                editingPlaceSlot = null
            },
            onDismiss = { editingPlaceSlot = null },
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.NotificationsActive,
) {
    val c = Nanar.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconDisc(
            icon = icon,
            tint = if (checked) c.amber else c.textSecondary,
            container = if (checked) c.amberContainer else c.cardElevated,
            size = 36.dp,
            iconSize = 18.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        OneUiSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}
