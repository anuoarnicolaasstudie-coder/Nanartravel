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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import nl.nanartravel.app.alerts.PlatformAlert
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.design.LivingCanvas
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.liquid.liquefiable
import nl.nanartravel.app.ui.liquid.rememberLiquidState

@Composable
private fun GalleryFrame(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    NanarDesignTheme(themeMode = themeMode) {
        LivingCanvas(Modifier.fillMaxSize()) {
            content()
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
    GalleryFrame(ThemeMode.LIGHT) { ControlsAndBadgesGallery() }
}

@Preview(name = "Kit Controls & Badges — Dark", showBackground = true, widthDp = 412, heightDp = 1280)
@Composable
fun KitGalleryControlsDarkPreview() {
    GalleryFrame(ThemeMode.DARK) { ControlsAndBadgesGallery() }
}

@Preview(name = "Kit Chrome & Overlays — Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGalleryChromeLightPreview() {
    GalleryFrame(ThemeMode.LIGHT) { ChromeAndOverlaysShowcase() }
}

@Preview(name = "Kit Chrome & Overlays — Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGalleryChromeDarkPreview() {
    GalleryFrame(ThemeMode.DARK) { ChromeAndOverlaysShowcase() }
}

@Preview(name = "Kit Sheet & Portal — Light", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGallerySheetLightPreview() {
    GalleryFrame(ThemeMode.LIGHT) { SheetShowcase() }
}

@Preview(name = "Kit Sheet & Portal — Dark", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun KitGallerySheetDarkPreview() {
    GalleryFrame(ThemeMode.DARK) { SheetShowcase() }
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
    GalleryFrame(ThemeMode.LIGHT) { DockMorphShowcase() }
}

@Preview(name = "Kit Dock Morph — Dark", showBackground = true, widthDp = 412, heightDp = 480)
@Composable
fun KitGalleryDockMorphDarkPreview() {
    GalleryFrame(ThemeMode.DARK) { DockMorphShowcase() }
}
