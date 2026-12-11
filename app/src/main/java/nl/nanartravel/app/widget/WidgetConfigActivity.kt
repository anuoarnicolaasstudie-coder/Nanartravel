package nl.nanartravel.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.alerts.NextTripWidget
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.design.CardShape
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.design.resolveGlassPalette
import nl.nanartravel.app.ui.i18n.LocalAppStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.currentThemeStrings
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.ui.i18n.widget

/**
 * Per-instance One UI widget customization screen launched from One UI Home (`Settings`) or on placement
 * (`reconfigurable|configuration_optional`).
 */
class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(
            RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val providerClass = AppWidgetManager.getInstance(this)
            .getAppWidgetInfo(appWidgetId)
            ?.provider
            ?.className
        val isDepartures = providerClass == DeparturesWidget::class.java.name
        val container = (application as NanartravelApplication).container
        val widgetPrefs = WidgetPreferences(this)

        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false

        setContent {
            val appearanceMode by container.settings.appearanceMode.collectAsStateWithLifecycle()
            val glassThemeStyle by container.settings.glassThemeStyle.collectAsStateWithLifecycle()
            val language by container.settings.language.collectAsStateWithLifecycle()
            val savedRoutes by container.savedRoutes.routes.collectAsStateWithLifecycle(initialValue = emptyList())

            CompositionLocalProvider(LocalAppStrings provides stringsFor(language)) {
                NanarDesignTheme(appearanceMode = appearanceMode, glassThemeStyle = glassThemeStyle) {
                    val isDark = NanarDesign.colors.isDark
                    val view = LocalView.current
                    if (!view.isInEditMode) {
                        SideEffect {
                            val window = (view.context as Activity).window
                            val controller = WindowCompat.getInsetsController(window, view)
                            controller.isAppearanceLightStatusBars = !isDark
                            controller.isAppearanceLightNavigationBars = !isDark
                        }
                    }

                    WidgetConfigScreen(
                        appWidgetId = appWidgetId,
                        isDepartures = isDepartures,
                        container = container,
                        widgetPrefs = widgetPrefs,
                        appAppearance = appearanceMode,
                        appGlassStyle = glassThemeStyle,
                        savedRoutes = savedRoutes,
                        onCancel = { finish() },
                        onSaved = {
                            setResult(
                                RESULT_OK,
                                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
                            )
                            finish()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetConfigScreen(
    appWidgetId: Int,
    isDepartures: Boolean,
    container: AppContainer,
    widgetPrefs: WidgetPreferences,
    appAppearance: AppearanceMode,
    appGlassStyle: GlassThemeStyle,
    savedRoutes: List<SavedRoute>,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
) {
    val s = currentStrings
    val ws = s.widget
    val themeStrings = currentThemeStrings
    val colors = NanarDesign.colors
    val context = LocalContext.current

    val initialTrip = remember(appWidgetId) { widgetPrefs.tripConfig(appWidgetId) }
    val initialBoard = remember(appWidgetId) { widgetPrefs.boardConfig(appWidgetId) }

    var selectedRouteId by remember { mutableStateOf(initialTrip.savedRouteId) }
    var reversed by remember { mutableStateOf(initialTrip.reversed) }
    var showLeaveAt by remember { mutableStateOf(initialTrip.showLeaveAt) }

    var selectedStationJson by remember { mutableStateOf(initialBoard.stationJson) }
    var modeFilter by remember { mutableStateOf(initialBoard.modeFilter) }
    var stationQuery by remember { mutableStateOf("") }
    var stationResults by remember { mutableStateOf(container.transit.boardStations.take(12)) }

    var appearanceOverride by remember {
        mutableStateOf(if (isDepartures) initialBoard.appearanceOverride else initialTrip.appearanceOverride)
    }
    var glassStyleOverride by remember {
        mutableStateOf(if (isDepartures) initialBoard.glassStyleOverride else initialTrip.glassStyleOverride)
    }
    var useBlurGlass by remember {
        mutableStateOf(if (isDepartures) initialBoard.useBlurGlass else initialTrip.useBlurGlass)
    }
    var opacityPercent by remember {
        mutableIntStateOf(if (isDepartures) initialBoard.opacityPercent else initialTrip.opacityPercent)
    }

    LaunchedEffect(stationQuery) {
        stationResults = if (stationQuery.isBlank()) {
            container.transit.boardStations.take(12)
        } else {
            container.transit.searchStations(stationQuery).take(12)
        }
    }

    val effectiveAppearance = appearanceOverride ?: appAppearance
    val effectiveIsDark = when (effectiveAppearance) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.DARK_AMOLED -> true
        AppearanceMode.LIGHT -> false
    }
    val effectiveStyle = glassStyleOverride ?: appGlassStyle
    val previewPalette = remember(effectiveStyle, effectiveIsDark) {
        widgetPaletteFor(effectiveStyle, effectiveIsDark)
    }
    val previewAlpha = resolvedBackgroundAlpha(useBlurGlass, opacityPercent)
    val previewBg = Color(surfaceColorWithAlpha(previewPalette.surfaceRgb, previewAlpha))
    val previewPrimary = Color(previewPalette.primary)
    val previewSecondary = Color(previewPalette.secondary)
    val previewAccent = Color(previewPalette.accent)

    val defaultBoardStation = remember(container.settings.boardStationJson.value) {
        container.settings.boardStationJson.value?.let(JourneyCodec::decodeStation)
            ?: container.transit.boardStations.firstOrNull()
    }
    val activeRoute = selectedRouteId?.let { id -> savedRoutes.firstOrNull { it.id == id } }
        ?: NextTripWidget.routeOf(savedRoutes)
    val activeStation = selectedStationJson?.let(JourneyCodec::decodeStation) ?: defaultBoardStation

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Text(
            text = if (isDepartures) ws.configTitleBoard else ws.configTitleTrip,
            style = MaterialTheme.typography.headlineSmall,
            color = colors.textPrimary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )

        // Top ~35% live widget preview over subtle wallpaper gradient.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(CardShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF1A365D),
                            Color(0xFF2B6CB0),
                            Color(0xFF805AD5),
                        ),
                    ),
                )
                .padding(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = ws.configPreviewLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
                WidgetPreviewCard(
                    isDepartures = isDepartures,
                    bg = previewBg,
                    primary = previewPrimary,
                    secondary = previewSecondary,
                    accent = previewAccent,
                    route = activeRoute,
                    reversed = reversed,
                    showLeaveAt = showLeaveAt,
                    station = activeStation,
                    modeFilter = modeFilter,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            SectionTitle(ws.configSectionContent)

            if (!isDepartures) {
                FieldLabel(ws.configRouteLabel)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionRow(
                        label = ws.configRouteAuto,
                        selected = selectedRouteId == null,
                        onClick = { selectedRouteId = null },
                    )
                    savedRoutes.forEach { route ->
                        OptionRow(
                            label = effectiveRouteLabel(route, reversed),
                            selected = selectedRouteId == route.id,
                            onClick = { selectedRouteId = route.id },
                        )
                    }
                }

                FieldLabel(ws.configDirectionLabel)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionChip(
                        label = ws.configDirectionNormal,
                        selected = !reversed,
                        modifier = Modifier.weight(1f),
                        onClick = { reversed = false },
                    )
                    OptionChip(
                        label = ws.configDirectionReversed,
                        selected = reversed,
                        modifier = Modifier.weight(1f),
                        onClick = { reversed = true },
                    )
                }

                ToggleRow(
                    title = ws.configShowLeaveAt,
                    subtitle = null,
                    checked = showLeaveAt,
                    onCheckedChange = { showLeaveAt = it },
                )
            } else {
                FieldLabel(ws.configModeFilterLabel)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionChip(
                        label = ws.modeAll,
                        selected = modeFilter == BoardModeFilter.ALL,
                        modifier = Modifier.weight(1f),
                        onClick = { modeFilter = BoardModeFilter.ALL },
                    )
                    OptionChip(
                        label = ws.modeTrainOnly,
                        selected = modeFilter == BoardModeFilter.TRAIN_ONLY,
                        modifier = Modifier.weight(1f),
                        onClick = { modeFilter = BoardModeFilter.TRAIN_ONLY },
                    )
                    OptionChip(
                        label = ws.modeLocalOnly,
                        selected = modeFilter == BoardModeFilter.LOCAL_TRANSIT,
                        modifier = Modifier.weight(1f),
                        onClick = { modeFilter = BoardModeFilter.LOCAL_TRANSIT },
                    )
                }

                FieldLabel(ws.configStationLabel)
                OutlinedTextField(
                    value = stationQuery,
                    onValueChange = { stationQuery = it },
                    placeholder = { Text(ws.configStationSearchHint) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = InnerCardShape,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionRow(
                        label = ws.configStationAuto,
                        selected = selectedStationJson == null,
                        onClick = { selectedStationJson = null },
                    )
                    stationResults.forEach { station ->
                        val encoded = remember(station) { JourneyCodec.encodeStation(station) }
                        OptionRow(
                            label = station.name,
                            selected = selectedStationJson == encoded || activeStation?.id == station.id && selectedStationJson != null,
                            onClick = { selectedStationJson = encoded },
                        )
                    }
                }
            }

            SectionTitle(ws.configSectionAppearance)

            FieldLabel(ws.configThemeLabel)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OptionChip(ws.configMatchApp, appearanceOverride == null, onClick = { appearanceOverride = null })
                OptionChip(ws.configThemeSystem, appearanceOverride == AppearanceMode.SYSTEM, onClick = { appearanceOverride = AppearanceMode.SYSTEM })
                OptionChip(ws.configThemeDark, appearanceOverride == AppearanceMode.DARK_AMOLED, onClick = { appearanceOverride = AppearanceMode.DARK_AMOLED })
                OptionChip(ws.configThemeLight, appearanceOverride == AppearanceMode.LIGHT, onClick = { appearanceOverride = AppearanceMode.LIGHT })
            }

            FieldLabel(ws.configStyleLabel)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OptionChip(ws.configMatchApp, glassStyleOverride == null, onClick = { glassStyleOverride = null })
                GlassThemeStyle.entries.forEach { style ->
                    val stylePalette = remember(style, effectiveIsDark) { resolveGlassPalette(style, effectiveIsDark) }
                    GlassSwatchChip(
                        label = themeStrings.themeName(style),
                        dots = stylePalette.previewDots,
                        selected = glassStyleOverride == style,
                        onClick = { glassStyleOverride = style },
                    )
                }
            }

            ToggleRow(
                title = ws.configBlurGlass,
                subtitle = ws.configBlurGlassSubtitle,
                checked = useBlurGlass,
                onCheckedChange = { useBlurGlass = it },
            )

            FieldLabel("${ws.configOpacityLabel}: ${if (useBlurGlass) "$opacityPercent%" else "100%"}")
            Slider(
                value = (if (useBlurGlass) opacityPercent else 100).toFloat(),
                onValueChange = { raw ->
                    useBlurGlass = true
                    opacityPercent = raw.roundToInt().coerceIn(MIN_BLUR_OPACITY_PERCENT, MAX_BLUR_OPACITY_PERCENT)
                },
                valueRange = MIN_BLUR_OPACITY_PERCENT.toFloat()..MAX_BLUR_OPACITY_PERCENT.toFloat(),
                colors = SliderDefaults.colors(thumbColor = colors.signal, activeTrackColor = colors.signal),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OptionChip(ws.opacityClear, useBlurGlass && opacityPercent == 35) {
                    useBlurGlass = true
                    opacityPercent = 35
                }
                OptionChip(ws.opacityFrosted, useBlurGlass && opacityPercent == 60) {
                    useBlurGlass = true
                    opacityPercent = 60
                }
                OptionChip(ws.opacityTinted, useBlurGlass && opacityPercent == 80) {
                    useBlurGlass = true
                    opacityPercent = 80
                }
                OptionChip(ws.opacitySolid, !useBlurGlass) {
                    useBlurGlass = false
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = Capsule,
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(ws.configCancel)
            }
            Button(
                onClick = {
                    if (isDepartures) {
                        widgetPrefs.saveBoardConfig(
                            appWidgetId,
                            BoardWidgetConfig(
                                stationJson = selectedStationJson,
                                modeFilter = modeFilter,
                                appearanceOverride = appearanceOverride,
                                glassStyleOverride = glassStyleOverride,
                                useBlurGlass = useBlurGlass,
                                opacityPercent = opacityPercent,
                            ),
                        )
                        container.appScope.launch {
                            DeparturesWidget.update(context, container, targetIds = intArrayOf(appWidgetId))
                        }
                    } else {
                        widgetPrefs.saveTripConfig(
                            appWidgetId,
                            TripWidgetConfig(
                                savedRouteId = selectedRouteId,
                                reversed = reversed,
                                showLeaveAt = showLeaveAt,
                                appearanceOverride = appearanceOverride,
                                glassStyleOverride = glassStyleOverride,
                                useBlurGlass = useBlurGlass,
                                opacityPercent = opacityPercent,
                            ),
                        )
                        container.appScope.launch {
                            NextTripWidget.update(context, container, targetIds = intArrayOf(appWidgetId))
                        }
                    }
                    onSaved()
                },
                shape = Capsule,
                colors = ButtonDefaults.buttonColors(containerColor = colors.ink, contentColor = colors.onInk),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(ws.configSave)
            }
        }
    }
}

@Composable
private fun WidgetPreviewCard(
    isDepartures: Boolean,
    bg: Color,
    primary: Color,
    secondary: Color,
    accent: Color,
    route: SavedRoute?,
    reversed: Boolean,
    showLeaveAt: Boolean,
    station: Station?,
    modeFilter: BoardModeFilter,
) {
    val ws = currentStrings.widget
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(bg, CardShape)
            .border(1.dp, Color.White.copy(alpha = 0.25f), CardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!isDepartures) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = route?.let { effectiveRouteLabel(it, reversed) } ?: ws.configRouteAuto,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = "17:36 → 17:58",
                style = MaterialTheme.typography.headlineSmall,
                color = primary,
                fontWeight = FontWeight.Bold,
            )
            if (showLeaveAt) {
                Text(
                    text = ws.leaveAt("17:30"),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
            }
        } else {
            val filterLabel = when (modeFilter) {
                BoardModeFilter.ALL -> null
                BoardModeFilter.TRAIN_ONLY -> ws.modeTrainOnly
                BoardModeFilter.LOCAL_TRANSIT -> ws.modeLocalOnly
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = station?.shortName ?: ws.configStationAuto,
                    style = MaterialTheme.typography.titleMedium,
                    color = primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (filterLabel != null) {
                    Text(
                        text = filterLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = secondary,
                    )
                }
            }
            Text(
                text = "17:36 · 17:44 · 17:51",
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = NanarDesign.colors.textPrimary,
    )
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = NanarDesign.colors.textSecondary,
    )
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = NanarDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(InnerCardShape)
            .background(if (selected) colors.signalContainer else colors.cardElevated)
            .border(1.dp, if (selected) colors.signal else colors.hairline, InnerCardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.signal, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = NanarDesign.colors
    Box(
        modifier = modifier
            .clip(Capsule)
            .background(if (selected) colors.signalContainer else colors.cardElevated)
            .border(1.dp, if (selected) colors.signal else colors.hairline, Capsule)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.signal else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GlassSwatchChip(
    label: String,
    dots: List<Color>,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = NanarDesign.colors
    Row(
        modifier = Modifier
            .clip(Capsule)
            .background(if (selected) colors.signalContainer else colors.cardElevated)
            .border(1.dp, if (selected) colors.signal else colors.hairline, Capsule)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-3).dp)) {
            dots.forEach { dot ->
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(dot, CircleShape)
                        .border(0.75.dp, colors.textPrimary.copy(alpha = 0.2f), CircleShape),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.signal else colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = NanarDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(InnerCardShape)
            .background(colors.cardElevated)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
