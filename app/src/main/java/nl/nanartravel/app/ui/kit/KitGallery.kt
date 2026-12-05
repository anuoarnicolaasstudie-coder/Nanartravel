package nl.nanartravel.app.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import nl.nanartravel.app.alerts.PlatformAlert
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.LivingCanvas
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.design.NanarPowerState
import nl.nanartravel.app.ui.liquid.liquefiable
import nl.nanartravel.app.ui.liquid.rememberLiquidState

@Composable
private fun GalleryFrame(
    appearanceMode: AppearanceMode,
    glassThemeStyle: GlassThemeStyle = GlassThemeStyle.OBSIDIAN,
    lowPower: Boolean = false,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val powerState = remember(lowPower) {
        NanarPowerState(isOsBatterySaverInitial = lowPower, isManualLowPowerInitial = lowPower)
    }
    NanarDesignTheme(appearanceMode = appearanceMode, glassThemeStyle = glassThemeStyle, reducedMotion = reducedMotion) {
        CompositionLocalProvider(LocalNanarPowerState provides powerState) {
            LivingCanvas(Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = NanarDesign.colors.textSecondary,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControlsAndCardsShowcase(liquid: nl.nanartravel.app.ui.liquid.LiquidState) {
    var checked by remember { mutableStateOf(true) }
    var segment by remember { mutableStateOf("Vertrek") }
    var filterSelected by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel("Buttons & Chips")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidButton("Start reis", onClick = {}, style = LiquidButtonStyle.Ink, size = LiquidButtonSize.L, icon = Icons.Rounded.DirectionsTransit)
            LiquidButton("Signaal", onClick = {}, style = LiquidButtonStyle.Signal, size = LiquidButtonSize.M)
            LiquidButton("Glas", onClick = {}, style = LiquidButtonStyle.Glass, size = LiquidButtonSize.S, liquidState = liquid)
            LiquidButton("Tekst", onClick = {}, style = LiquidButtonStyle.Plain, size = LiquidButtonSize.S)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LiquidIconButton(Icons.Rounded.SwapVert, "Wisselen", onClick = {}, glass = true, liquidState = liquid)
            LiquidIconButton(Icons.Rounded.Search, "Zoeken", onClick = {})
            ControlCapsule(liquidState = liquid) {
                LiquidIconButton(Icons.Rounded.Refresh, "Vernieuwen", onClick = {})
                LiquidIconButton(Icons.Rounded.Bookmark, "Bewaren", onClick = {})
                LiquidIconButton(Icons.Rounded.Share, "Delen", onClick = {})
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidChip("Thuis", onClick = {}, selected = true, liquidState = liquid)
            LiquidChip("Werk", onClick = {}, selected = false, liquidState = liquid)
            LiquidFilterChip("Trein", selected = filterSelected, onClick = { filterSelected = !filterSelected }, leadingIcon = Icons.Rounded.Train, liquidState = liquid)
        }

        SectionLabel("Selection")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LiquidSwitch(checked = checked, onCheckedChange = { checked = it })
            LiquidSwitch(checked = !checked, onCheckedChange = {})
        }
        LiquidSegmented(
            options = listOf("Vertrek", "Aankomst", "2D"),
            selected = segment,
            label = { it },
            onSelect = { segment = it },
            liquidState = liquid,
        )

        SectionLabel("Cards & Grouped Rows")
        LiquidCard(onClick = {}) {
            Text("Utrecht Centraal -> Eindhoven", style = MaterialTheme.typography.titleMedium, color = NanarDesign.colors.textPrimary)
            Text("Elke 10 min • Spoor 18", style = MaterialTheme.typography.bodySmall, color = NanarDesign.colors.textSecondary)
        }
        RowGroup {
            ListRow(title = "Thema", subtitle = "Systeem", index = 0, count = 2, trailing = { LiquidSwitch(true, {}) })
            ListRow(title = "Meldingen", subtitle = "Spoorwijzigingen actief", index = 1, count = 2, onClick = {})
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BadgesShowcase() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel("Badges, Skeleton & Empty State")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OperatorBadge(Operator.NS, TransitMode.INTERCITY, "IC 3559", showOperatorName = true)
            OperatorBadge(Operator.UOV, TransitMode.BUS, "28")
            PlatformBadge(TransitMode.INTERCITY, platform = "15", plannedPlatform = "15")
            PlatformBadge(TransitMode.INTERCITY, platform = "19b", plannedPlatform = "18")
            DelayChip(delayMin = 0, showOnTime = true)
            DelayChip(delayMin = 2)
            DelayChip(delayMin = 9)
            DataSourcePill(DataSourceStatus.LIVE_NS)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CrowdIndicator(CrowdLevel.QUIET, showLabel = true)
            CrowdIndicator(CrowdLevel.MEDIUM, showLabel = true)
            CrowdIndicator(CrowdLevel.BUSY, showLabel = true)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusBadge("Alle treinen op tijd", ok = true)
            StatusBadge("Spoorwijziging", ok = false)
            StatusBadge("Storing Utrecht - Eindhoven", ok = false, severe = true)
        }
        LiquidSkeletonCard()
        LiquidEmptyState(
            icon = Icons.Rounded.Train,
            title = "Geen ritten gevonden",
            message = "Pas je vertrektijd aan of probeer een ander station.",
            actionLabel = "Opnieuw proberen",
            onAction = {},
        )
    }
}

@Composable
private fun ChromeAndOverlaysShowcase() {
    val tabLiquid = rememberLiquidState()
    var activeTab by remember { mutableStateOf(LiquidTab.PLANNER) }
    var dockCollapsed by remember { mutableStateOf(false) }
    var hour by remember { mutableIntStateOf(8) }
    var minute by remember { mutableIntStateOf(25) }
    val snackbarState = remember {
        LiquidSnackbarState().apply { show("Reis opgeslagen", actionLabel = "Bekijk") }
    }
    val sampleAlert = remember {
        PlatformAlert(
            key = "ut-ehv-15",
            routeLabel = "Utrecht -> Eindhoven",
            lineName = "IC 3559",
            direction = "Eindhoven",
            stationName = "Utrecht Centraal",
            time = LocalDateTime.of(2026, 11, 13, 17, 14),
            oldPlatform = "15",
            newPlatform = "19b",
        )
    }

    Box(Modifier.fillMaxSize()) {
        LiquidViewingLayout(
            title = "Nanartravel",
            compactTitle = "Reisplanner",
            tabLiquid = tabLiquid,
            onRefresh = {},
            viewingContent = {
                StatusBadge("Spoorwijziging op je traject", ok = false)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Over 6 min • Utrecht Centraal",
                    style = MaterialTheme.typography.titleMedium,
                    color = NanarDesign.colors.textPrimary,
                )
            },
            bottomDock = { collapsed, expand ->
                LiquidDock(
                    collapsed = collapsed || dockCollapsed,
                    onExpand = { dockCollapsed = false; expand() },
                    liquidState = tabLiquid,
                    compactContent = {
                        Text("Utrecht -> Eindhoven", style = MaterialTheme.typography.labelLarge, color = NanarDesign.colors.textPrimary)
                    },
                    expandedContent = {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("Utrecht -> Eindhoven", style = MaterialTheme.typography.titleSmall, color = NanarDesign.colors.textPrimary)
                                Text("Vertrek 08:25 • 2 opties", style = MaterialTheme.typography.bodySmall, color = NanarDesign.colors.textSecondary)
                            }
                            LiquidButton("Plan", onClick = { dockCollapsed = !dockCollapsed }, size = LiquidButtonSize.S)
                        }
                    },
                )
            },
        ) {
            item { Spacer(Modifier.height(148.dp)) }
            item {
                LiquidCard {
                    Text("Tijdstip kiezen", style = MaterialTheme.typography.titleSmall, color = NanarDesign.colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        LiquidWheelPicker(count = 24, initialValue = hour, label = "Uur", onValueChange = { hour = it }, modifier = Modifier.width(84.dp))
                        Text(":", style = MaterialTheme.typography.headlineSmall, color = NanarDesign.colors.textSecondary)
                        LiquidWheelPicker(count = 60, initialValue = minute, label = "Minuut", onValueChange = { minute = it }, modifier = Modifier.width(84.dp))
                    }
                }
            }
            item {
                LiquidCard {
                    Text("Reisopties", style = MaterialTheme.typography.titleSmall, color = NanarDesign.colors.textPrimary)
                    Text("Directe Intercity • 52 min", style = MaterialTheme.typography.bodySmall, color = NanarDesign.colors.textSecondary)
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 236.dp),
        ) {
            LiquidBanner(alert = sampleAlert, onDismiss = {}, liquidState = tabLiquid)
            LiquidSnackbar(state = snackbarState, liquidState = tabLiquid, onAction = {})
        }
        LiquidNavBar(
            currentTab = activeTab,
            savedAlertCount = 2,
            onSelectTab = { activeTab = it },
            liquidState = tabLiquid,
            showAddRoute = activeTab == LiquidTab.SAVED,
            onAddRoute = {},
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun SheetShowcase() {
    val tabLiquid = rememberLiquidState()
    LiquidSheetScene(activeTabLiquid = tabLiquid) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .liquefiable(tabLiquid)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LargeTitle(title = "Reisplanner")
            LiquidCard {
                Text("Utrecht Centraal -> Eindhoven", style = MaterialTheme.typography.titleMedium, color = NanarDesign.colors.textPrimary)
                Text("17:14 - 18:06 • Spoor 15", style = MaterialTheme.typography.bodySmall, color = NanarDesign.colors.textSecondary)
            }
        }
        LiquidSheet(
            onDismissRequest = {},
            paneTitle = "Reisdetails",
            footer = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ControlCapsule(liquidState = LocalSheetLiquid.current) {
                        LiquidIconButton(Icons.Rounded.Refresh, "Vernieuwen", onClick = {})
                        LiquidIconButton(Icons.Rounded.Bookmark, "Bewaren", onClick = {})
                        LiquidIconButton(Icons.Rounded.Notifications, "Herinnering", onClick = {})
                    }
                    LiquidButton(
                        text = "Start reis",
                        onClick = {},
                        style = LiquidButtonStyle.Ink,
                        icon = Icons.Rounded.DirectionsTransit,
                        modifier = Modifier.weight(1f),
                    )
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .sheetInsets()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OperatorBadge(Operator.NS, TransitMode.INTERCITY, "IC 3559")
                    PlatformBadge(TransitMode.INTERCITY, platform = "19b", plannedPlatform = "18")
                    DelayChip(delayMin = 2)
                }
                Text("Utrecht Centraal -> Eindhoven", style = MaterialTheme.typography.titleLarge, color = NanarDesign.colors.textPrimary)
                RowGroup {
                    ListRow(title = "17:14 Utrecht Centraal", subtitle = "Spoor 19b (was 18)", index = 0, count = 2, trailing = { CrowdIndicator(CrowdLevel.MEDIUM) })
                    ListRow(title = "18:06 Eindhoven Centraal", subtitle = "Spoor 2 • 52 min", index = 1, count = 2)
                }
            }
        }
    }
}

@Composable
private fun ControlsAndBadgesGallery() {
    val backdrop = rememberLiquidState()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().liquefiable(backdrop))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ControlsAndCardsShowcase(backdrop)
            BadgesShowcase()
        }
    }
}

@Preview(name = "Kit Controls & Badges — Light", showBackground = true, widthDp = 412, heightDp = 1280)
@Composable
fun KitGalleryControlsLightPreview() {
    GalleryFrame(AppearanceMode.LIGHT) { ControlsAndBadgesGallery() }
}

@Preview(name = "Kit Controls & Badges — Dark", showBackground = true, widthDp = 412, heightDp = 1280)
@Composable
fun KitGalleryControlsDarkPreview() {
    GalleryFrame(AppearanceMode.DARK_AMOLED) { ControlsAndBadgesGallery() }
}

@Preview(name = "Kit Chrome & Overlays — Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGalleryChromeLightPreview() {
    GalleryFrame(AppearanceMode.LIGHT) { ChromeAndOverlaysShowcase() }
}

@Preview(name = "Kit Chrome & Overlays — Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGalleryChromeDarkPreview() {
    GalleryFrame(AppearanceMode.DARK_AMOLED) { ChromeAndOverlaysShowcase() }
}

@Preview(name = "Kit Sheet & Portal — Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGallerySheetLightPreview() {
    GalleryFrame(AppearanceMode.LIGHT) { SheetShowcase() }
}

@Preview(name = "Kit Sheet & Portal — Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGallerySheetDarkPreview() {
    GalleryFrame(AppearanceMode.DARK_AMOLED) { SheetShowcase() }
}

@Composable
private fun DockMorphShowcase() {
    val backdrop = rememberLiquidState()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().liquefiable(backdrop))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            listOf(0f, 0.5f, 1f).forEach { progress ->
                SectionLabel("LiquidDock morph = $progress")
                LiquidDock(
                    collapsed = progress >= 0.5f,
                    onExpand = {},
                    liquidState = backdrop,
                    morphProgressOverride = progress,
                    compactContent = {
                        Text(
                            "Utrecht -> Eindhoven",
                            style = MaterialTheme.typography.labelLarge,
                            color = NanarDesign.colors.textPrimary,
                        )
                    },
                    expandedContent = {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    "Utrecht -> Eindhoven",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NanarDesign.colors.textPrimary,
                                )
                                Text(
                                    "Vertrek 08:25 • 2 opties",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NanarDesign.colors.textSecondary,
                                )
                            }
                            LiquidButton("Plan", onClick = {}, size = LiquidButtonSize.S)
                        }
                    },
                )
            }
        }
    }
}

@Preview(name = "Kit Dock Morph — Light", showBackground = true, widthDp = 412, heightDp = 480)
@Composable
fun KitGalleryDockMorphLightPreview() {
    GalleryFrame(AppearanceMode.LIGHT) { DockMorphShowcase() }
}

@Preview(name = "Kit Dock Morph — Dark", showBackground = true, widthDp = 412, heightDp = 480)
@Composable
fun KitGalleryDockMorphDarkPreview() {
    GalleryFrame(AppearanceMode.DARK_AMOLED) { DockMorphShowcase() }
}

@Composable
private fun LowPowerChromeShowcase() {
    val tabLiquid = rememberLiquidState()
    Box(Modifier.fillMaxSize()) {
        LiquidViewingLayout(
            title = "Departures",
            compactTitle = "Departures · Near me",
            tabLiquid = tabLiquid,
            viewingContent = {
                StatusBadge("10 departures cancelled", ok = false, severe = true)
            },
            bottomDock = { collapsed, expand ->
                LiquidDock(
                    collapsed = collapsed,
                    onExpand = expand,
                    liquidState = tabLiquid,
                    compactContent = {
                        Text("Near me", style = MaterialTheme.typography.labelLarge, color = NanarDesign.colors.textPrimary)
                    },
                    expandedContent = {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiquidChip("Search station, bus...", onClick = {}, leadingIcon = Icons.Rounded.Search, modifier = Modifier.weight(1f))
                            LiquidChip("Near me", onClick = {}, selected = true)
                        }
                    },
                )
            },
        ) {
            items(6) { idx ->
                LiquidCard(onClick = {}) {
                    Text("21:${31 + idx}  Utrecht CS · Bus 341", style = MaterialTheme.typography.titleMedium, color = NanarDesign.colors.textPrimary)
                    Text("Cancelled · Ina Boudier-Bakkerlaan", style = MaterialTheme.typography.bodySmall, color = NanarDesign.colors.delayRed)
                }
            }
        }
        LiquidNavBar(
            currentTab = LiquidTab.DEPARTURES,
            savedAlertCount = 2,
            onSelectTab = {},
            liquidState = tabLiquid,
            showAddRoute = false,
            onAddRoute = {},
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Preview(name = "Kit Low Power Petrol — Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGalleryLowPowerPetrolDarkPreview() {
    GalleryFrame(AppearanceMode.DARK_AMOLED, GlassThemeStyle.PETROL, lowPower = true, reducedMotion = true) {
        LowPowerChromeShowcase()
    }
}

@Preview(name = "Kit Low Power Petrol — Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGalleryLowPowerPetrolLightPreview() {
    GalleryFrame(AppearanceMode.LIGHT, GlassThemeStyle.PETROL, lowPower = true, reducedMotion = true) {
        LowPowerChromeShowcase()
    }
}

@Composable
private fun PopoverShowcase() {
    val backdrop = rememberLiquidState()
    var open by remember { mutableStateOf(true) }
    val bellCapture = remember { BoundsCapture() }
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .liquefiable(backdrop)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LargeTitle(title = "Reisdetails")
            repeat(3) {
                LiquidCard {
                    Text("14:32 -> 16:31 • IC 3954", style = MaterialTheme.typography.titleMedium, color = NanarDesign.colors.textPrimary)
                    Text("Utrecht Centraal -> Van Vollenhovenlaan", style = MaterialTheme.typography.bodySmall, color = NanarDesign.colors.textSecondary)
                }
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidButton("Start trip", onClick = {}, modifier = Modifier.weight(1f), liquidState = backdrop)
            ControlCapsule(liquidState = backdrop) {
                LiquidIconButton(Icons.Rounded.Refresh, "Refresh", onClick = {})
                LiquidIconButton(Icons.Rounded.Bookmark, "Save", onClick = {})
                LiquidIconButton(
                    Icons.Rounded.Notifications,
                    "Reminder",
                    onClick = { open = !open },
                    modifier = Modifier.captureBounds(bellCapture),
                )
            }
        }
        val density = LocalDensity.current
        val previewAnchor = with(density) { Rect(350.dp.toPx(), 840.dp.toPx(), 398.dp.toPx(), 888.dp.toPx()) }
        LiquidPopover(
            visible = open,
            anchorBounds = bellCapture.boundsInRoot() ?: previewAnchor,
            onDismissRequest = { open = false },
            liquidState = backdrop,
            paneTitle = "Departure reminder",
        ) {
            Text("Departure reminder", style = MaterialTheme.typography.titleSmall, color = NanarDesign.colors.textPrimary)
            Spacer(Modifier.height(6.dp))
            LiquidSegmented(
                options = listOf("Off", "5 min", "10 min", "15 min"),
                selected = "10 min",
                label = { it },
                onSelect = {},
            )
        }
    }
}

@Preview(name = "Kit LiquidPopover — Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGalleryPopoverDarkPreview() {
    GalleryFrame(AppearanceMode.DARK_AMOLED, GlassThemeStyle.PETROL) { PopoverShowcase() }
}

@Preview(name = "Kit LiquidPopover Low Power — Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGalleryPopoverLowPowerDarkPreview() {
    GalleryFrame(AppearanceMode.DARK_AMOLED, GlassThemeStyle.PETROL, lowPower = true, reducedMotion = true) { PopoverShowcase() }
}
