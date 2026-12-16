package nl.nanartravel.app.ui.settings

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.repository.RouteHistoryRepository
import nl.nanartravel.app.data.repository.RouteHistoryRetention
import nl.nanartravel.app.data.repository.displayName
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.blurredCardBorder
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.design.nanarInnerCardShape
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.liquid.blurredGlassBorderBrush
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.history
import nl.nanartravel.app.ui.i18n.retentionLabel
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.kit.LiquidSheet
import nl.nanartravel.app.ui.kit.LiquidSwitch
import nl.nanartravel.app.ui.kit.ListRow
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.MorphSourceMode
import nl.nanartravel.app.ui.kit.RowGroup
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.morphSource
import nl.nanartravel.app.ui.kit.sheetInsets
import nl.nanartravel.app.ui.liquid.scaleFrost
import nl.nanartravel.app.ui.liquid.scaleTint
import nl.nanartravel.app.ui.motion.NanarMotion
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.planner.PlaceNameField
import nl.nanartravel.app.util.CrashLog
import nl.nanartravel.app.util.FieldTraceEntry
import nl.nanartravel.app.util.FieldTraces
import nl.nanartravel.app.util.openAppSettings

@Composable
internal fun SettingsSectionHeader(title: String, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = c.textSecondary,
        modifier = modifier.padding(start = 6.dp, top = 10.dp, bottom = 6.dp),
    )
}

@Composable
internal fun SettingsIconDisc(
    icon: ImageVector,
    tint: Color,
    container: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(Capsule)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
internal fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int,
    count: Int,
    icon: ImageVector = Icons.Rounded.NotificationsActive,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val still = shouldSnapMotion()
    val iconTint by animateColorAsState(
        targetValue = if (checked) c.amber else c.textSecondary,
        animationSpec = NanarMotion.calm(),
        label = "settingsToggleTint",
    )
    val iconBg by animateColorAsState(
        targetValue = if (checked) c.amberContainer else c.cardElevated,
        animationSpec = NanarMotion.calm(),
        label = "settingsToggleBg",
    )
    val iconPop = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(checked, designStyle) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (still) {
            iconPop.snapTo(1f)
        } else {
            iconPop.snapTo(if (checked) 1.18f else 0.9f)
            iconPop.animateTo(1f, NanarSprings.iconPop(designStyle))
        }
    }
    ListRow(
        title = title,
        subtitle = subtitle,
        index = index,
        count = count,
        onClick = { onCheckedChange(!checked) },
        leading = {
            SettingsIconDisc(
                icon = icon,
                tint = iconTint,
                container = iconBg,
                modifier = Modifier.graphicsLayer {
                    scaleX = iconPop.value
                    scaleY = iconPop.value
                },
            )
        },
        trailing = {
            LiquidSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.semantics { contentDescription = title },
            )
        },
    )
}

@Composable
internal fun PlacesGroup(
    home: Station?,
    work: Station?,
    extraPlaces: List<Station> = emptyList(),
    placeLabels: Map<String, String> = emptyMap(),
    onClearHome: () -> Unit,
    onClearWork: () -> Unit,
    onEditHome: (Rect?) -> Unit,
    onEditWork: (Rect?) -> Unit,
    onAddExtraPlace: (Rect?) -> Unit = {},
    onEditExtraPlace: (Int, Rect?) -> Unit = { _, _ -> },
    onRenamePlace: (Station, Rect?) -> Unit = { _, _ -> },
    onRemoveExtraPlace: (String) -> Unit = {},
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val totalCount = 3 + extraPlaces.size
    val homeBounds = remember { BoundsCapture() }
    val workBounds = remember { BoundsCapture() }
    val addBounds = remember { BoundsCapture() }
    val homeTitle = home?.let { placeLabels[it.id]?.takeIf(String::isNotBlank) } ?: s.homeLabel
    val workTitle = work?.let { placeLabels[it.id]?.takeIf(String::isNotBlank) } ?: s.workLabel

    RowGroup {
        ListRow(
            title = homeTitle,
            subtitle = home?.name ?: s.setHome,
            index = 0,
            count = totalCount,
            onClick = { onEditHome(homeBounds.boundsInRoot()) },
            modifier = Modifier.captureBounds(homeBounds).morphSource("settings_place_home", MorphSourceMode.Recess),
            leading = { SettingsIconDisc(Icons.Rounded.Home, tint = c.signal, container = c.signalContainer) },
            trailing = home?.let {
                {
                    PlaceRowActions(
                        label = homeTitle,
                        renameKey = "settings_rename_${it.id}",
                        onRename = { origin -> onRenamePlace(it, origin ?: homeBounds.boundsInRoot()) },
                        onClear = onClearHome,
                    )
                }
            },
        )
        ListRow(
            title = workTitle,
            subtitle = work?.name ?: s.setWork,
            index = 1,
            count = totalCount,
            onClick = { onEditWork(workBounds.boundsInRoot()) },
            modifier = Modifier.captureBounds(workBounds).morphSource("settings_place_work", MorphSourceMode.Recess),
            leading = { SettingsIconDisc(Icons.Rounded.Work, tint = c.signal, container = c.signalContainer) },
            trailing = work?.let {
                {
                    PlaceRowActions(
                        label = workTitle,
                        renameKey = "settings_rename_${it.id}",
                        onRename = { origin -> onRenamePlace(it, origin ?: workBounds.boundsInRoot()) },
                        onClear = onClearWork,
                    )
                }
            },
        )
        extraPlaces.forEachIndexed { idx, place ->
            val bounds = remember(place.id) { BoundsCapture() }
            val title = place.displayName(placeLabels)
            ListRow(
                title = title,
                subtitle = place.name,
                index = 2 + idx,
                count = totalCount,
                onClick = { onEditExtraPlace(idx, bounds.boundsInRoot()) },
                modifier = Modifier.captureBounds(bounds).morphSource("settings_place_extra_$idx", MorphSourceMode.Recess),
                leading = { SettingsIconDisc(Icons.Rounded.Place, tint = c.signal, container = c.signalContainer) },
                trailing = {
                    PlaceRowActions(
                        label = title,
                        renameKey = "settings_rename_${place.id}",
                        onRename = { origin -> onRenamePlace(place, origin ?: bounds.boundsInRoot()) },
                        onClear = { onRemoveExtraPlace(place.id) },
                    )
                },
            )
        }
        ListRow(
            title = ls.addPlace,
            subtitle = ls.chooseExtraPlaceHint,
            index = totalCount - 1,
            count = totalCount,
            onClick = { onAddExtraPlace(addBounds.boundsInRoot()) },
            modifier = Modifier.captureBounds(addBounds).morphSource("settings_place_add", MorphSourceMode.Recess),
            leading = { SettingsIconDisc(Icons.Rounded.Add, tint = c.signal, container = c.signalContainer) },
        )
    }
}

@Composable
private fun PlaceRowActions(
    label: String,
    renameKey: Any,
    onRename: (Rect?) -> Unit,
    onClear: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val renameBounds = remember { BoundsCapture() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        LiquidIconButton(
            icon = Icons.Rounded.Edit,
            contentDescription = "${ls.renamePlaceAction} $label",
            onClick = { onRename(renameBounds.boundsInRoot()) },
            tint = c.textSecondary,
            size = 40.dp,
            iconSize = 18.dp,
            modifier = Modifier.captureBounds(renameBounds).morphSource(renameKey),
        )
        LiquidIconButton(
            icon = Icons.Rounded.Close,
            contentDescription = "${s.clearPlace} $label",
            onClick = onClear,
            tint = c.textSecondary,
            size = 40.dp,
            iconSize = 18.dp,
        )
    }
}

@Composable
internal fun RenamePlaceSheet(
    place: Station,
    currentLabel: String,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
    origin: Rect? = null,
    originKey: Any? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    var draft by rememberSaveable(place.id, currentLabel) { mutableStateOf(currentLabel) }
    val focusRequester = remember { FocusRequester() }
    LiquidSheet(onDismissRequest = onDismiss, paneTitle = ls.renamePlaceTitle, origin = origin, originKey = originKey) {
        val dismissSheet = LocalLiquidSheetDismiss.current
        val snapMotion = shouldSnapMotion()
        LaunchedEffect(Unit) {
            if (!snapMotion) delay(180L)
            focusRequester.requestFocus()
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(ls.renamePlaceTitle, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
            Text(place.name, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            PlaceNameField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = ls.placeNamePlaceholder,
                modifier = Modifier.focusRequester(focusRequester),
            )
            Text(ls.renamePlaceHint, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidButton(
                    text = s.cancel,
                    onClick = dismissSheet,
                    style = LiquidButtonStyle.Glass,
                    modifier = Modifier.weight(1f),
                )
                LiquidButton(
                    text = ls.savePlaceName,
                    onClick = {
                        dismissSheet()
                        onSave(draft.trim().takeIf { it.isNotEmpty() })
                    },
                    style = LiquidButtonStyle.Ink,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun RouteHistorySettingsCard(
    retention: RouteHistoryRetention,
    count: Int,
    onSetRetention: (RouteHistoryRetention) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val h = currentStrings.history
    val still = shouldSnapMotion()
    val maxRoutes = RouteHistoryRepository.MAX_HISTORY_ROUTES
    val isFull = count >= maxRoutes
    val badgeFg by animateColorAsState(
        targetValue = if (isFull) c.onAmberContainer else c.textSecondary,
        animationSpec = NanarSprings.calm(still),
        label = "settingsHistoryBadgeFg",
    )
    val badgeBg by animateColorAsState(
        targetValue = if (isFull) c.amberContainer else c.cardElevated,
        animationSpec = NanarSprings.calm(still),
        label = "settingsHistoryBadgeBg",
    )
    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsIconDisc(Icons.Rounded.History, tint = c.signal, container = c.signalContainer)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(h.settingsTitle, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(h.settingsSubtitle(count, maxRoutes), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
            Text(
                text = h.countBadge(count, maxRoutes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = badgeFg,
                modifier = Modifier
                    .clip(Capsule)
                    .background(badgeBg, Capsule)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = h.settingsAutoDeleteLabel,
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(6.dp))
        LiquidSegmented(
            options = RouteHistoryRetention.entries,
            selected = retention,
            label = { h.retentionLabel(it) },
            onSelect = onSetRetention,
        )
        Spacer(Modifier.height(8.dp))
        Text(h.retentionSubtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        AnimatedVisibility(
            visible = count > 0,
            enter = expandVertically(NanarSprings.fluidMorph(still)) + fadeIn(NanarSprings.calm(still)),
            exit = shrinkVertically(NanarSprings.fluidMorph(still)) + fadeOut(NanarSprings.calm(still)),
        ) {
            Column {
                Spacer(Modifier.height(12.dp))
                LiquidButton(
                    text = h.settingsClearHistory,
                    onClick = onClearHistory,
                    style = LiquidButtonStyle.Glass,
                    size = LiquidButtonSize.S,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
internal fun GlassIntensityPreviewTile(
    intensity: GlassIntensity,
    lowPower: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val s = currentStrings
    val still = shouldSnapMotion()
    val frostDp by animateDpAsState(
        targetValue = when {
            lowPower -> 0.dp
            isBlurred -> scaleFrost(24.dp, intensity)
            else -> scaleFrost(10.dp, intensity)
        },
        animationSpec = NanarSprings.fluidMorph(designStyle, still),
        label = "glassPreviewFrost",
    )
    val glassFill by animateColorAsState(
        targetValue = when {
            lowPower && isBlurred -> c.chromeFallback
            lowPower -> c.panelFallback
            isBlurred -> scaleTint(c.chromeTint, intensity)
            else -> scaleTint(c.panelTint, intensity)
        },
        animationSpec = NanarSprings.calm(designStyle, still),
        label = "glassPreviewFill",
    )
    val label = when (intensity) {
        GlassIntensity.CLEAR -> s.effects.glassClear
        GlassIntensity.BALANCED -> s.effects.glassBalanced
        GlassIntensity.FROSTED -> s.effects.glassFrosted
    }
    val rim = remember(isBlurred, c.isDark, c.rimLight, c.hairline) {
        if (isBlurred) {
            blurredGlassBorderBrush(c.isDark)
        } else {
            Brush.verticalGradient(listOf(c.rimLight.copy(alpha = c.rimLight.alpha * 0.55f), c.hairline))
        }
    }
    val previewShape = nanarInnerCardShape()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(previewShape)
            .background(c.canvas)
            .border(0.75.dp, if (isBlurred) c.blurredCardBorder else c.hairline, previewShape),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(if (frostDp > 0.dp) Modifier.blur(frostDp) else Modifier)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1.4f).height(26.dp).clip(Capsule).background(c.signal.copy(alpha = 0.72f)))
            Box(Modifier.size(26.dp).clip(Capsule).background(c.amber.copy(alpha = 0.80f)))
            Box(Modifier.weight(1f).height(26.dp).clip(Capsule).background(c.onTime.copy(alpha = 0.72f)))
        }
        Row(
            modifier = Modifier
                .clip(Capsule)
                .background(glassFill, Capsule)
                .border(if (isBlurred) 1.dp else 0.75.dp, rim, Capsule)
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).clip(Capsule).background(c.signal))
            AnimatedContent(
                targetState = label,
                transitionSpec = {
                    if (still) {
                        fadeIn(NanarSprings.calm(true)) togetherWith fadeOut(NanarSprings.calm(true))
                    } else {
                        (slideInVertically(NanarSprings.fluidMorph(designStyle)) { it / 2 } +
                            fadeIn(NanarSprings.calm(designStyle))) togetherWith
                            (slideOutVertically(NanarSprings.fluidMorph(designStyle)) { -it / 2 } +
                                fadeOut(NanarSprings.calm(designStyle)))
                    }
                },
                label = "glassPreviewLabel",
            ) { shown ->
                Text(
                    text = shown,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary,
                )
            }
        }
    }
}

private fun Context.mayRunInBackground(): Boolean =
    getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) ?: true

@Composable
internal fun rememberBackgroundLimited(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    var limited by remember { mutableStateOf(!context.mayRunInBackground()) }
    LifecycleResumeEffect(context) {
        limited = !context.mayRunInBackground()
        onPauseOrDispose {}
    }
    return limited
}

@Composable
internal fun BackgroundLimitCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = NanarDesign.colors
    val s = currentStrings
    LiquidCard(modifier = modifier.fillMaxWidth(), color = c.amberContainer) {
        Text(s.backgroundLimitTitle, style = MaterialTheme.typography.titleSmall, color = c.onAmberContainer)
        Spacer(Modifier.height(4.dp))
        Text(s.backgroundLimitBody, style = MaterialTheme.typography.bodySmall, color = c.onAmberContainer)
        Spacer(Modifier.height(12.dp))
        LiquidButton(
            text = s.openSettingsLabel,
            onClick = { context.openAppSettings() },
            style = LiquidButtonStyle.Glass,
            size = LiquidButtonSize.M,
            contentColor = c.onAmberContainer,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun rememberCrashReport(): MutableState<String?> {
    if (LocalInspectionMode.current) return remember { mutableStateOf(null) }
    val context = LocalContext.current
    val state = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(context) {
        state.value = withContext(Dispatchers.IO) { CrashLog.read(context) }
    }
    return state
}

@Composable
internal fun CrashReportCard(text: String, onCleared: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = NanarDesign.colors
    val s = currentStrings
    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Text(s.crashReportTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(s.crashReportBody, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidButton(
                text = s.shareCrashReport,
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    runCatching { context.startActivity(Intent.createChooser(send, s.shareCrashReport)) }
                },
                style = LiquidButtonStyle.Ink,
                modifier = Modifier.weight(1f),
            )
            LiquidButton(
                text = s.clearCrashReport,
                onClick = {
                    CrashLog.clear(context)
                    onCleared()
                },
                style = LiquidButtonStyle.Glass,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun rememberTraces(): MutableState<List<FieldTraceEntry>> {
    if (LocalInspectionMode.current) return remember { mutableStateOf(emptyList()) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { mutableStateOf<List<FieldTraceEntry>>(emptyList()) }
    LifecycleResumeEffect(context) {
        val job = scope.launch(Dispatchers.IO) {
            state.value = FieldTraces.entries(context)
        }
        onPauseOrDispose { job.cancel() }
    }
    return state
}

@Composable
internal fun TracesCard(
    count: Int,
    onShare: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val ls = currentLiquidStrings
    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Text(ls.tracesTitle(count), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(ls.tracesSubtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidButton(
                text = ls.tracesShare,
                onClick = onShare,
                style = LiquidButtonStyle.Ink,
                modifier = Modifier.weight(1f),
            )
            LiquidButton(
                text = ls.tracesClear,
                onClick = onClear,
                style = LiquidButtonStyle.Glass,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
