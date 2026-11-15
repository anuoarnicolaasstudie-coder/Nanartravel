package nl.nanartravel.app.ui.settings

import android.content.Context
import android.content.Intent
import android.os.PowerManager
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
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidSwitch
import nl.nanartravel.app.ui.kit.ListRow
import nl.nanartravel.app.ui.kit.RowGroup
import nl.nanartravel.app.ui.liquid.scaleFrost
import nl.nanartravel.app.ui.liquid.scaleTint
import nl.nanartravel.app.util.CrashLog
import nl.nanartravel.app.util.FieldTraceEntry
import nl.nanartravel.app.util.FieldTraces
import nl.nanartravel.app.util.openAppSettings

@Composable
internal fun SettingsSectionHeader2(title: String, modifier: Modifier = Modifier) {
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
internal fun SettingsIconDisc2(
    icon: ImageVector,
    tint: Color,
    container: Color,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(Capsule)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
internal fun SettingsToggleRow2(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int,
    count: Int,
    icon: ImageVector = Icons.Rounded.NotificationsActive,
) {
    val c = NanarDesign.colors
    ListRow(
        title = title,
        subtitle = subtitle,
        index = index,
        count = count,
        onClick = { onCheckedChange(!checked) },
        leading = {
            SettingsIconDisc2(
                icon = icon,
                tint = if (checked) c.amber else c.textSecondary,
                container = if (checked) c.amberContainer else c.cardElevated,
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
internal fun PlacesGroup2(
    home: Station?,
    work: Station?,
    extraPlaces: List<Station> = emptyList(),
    onClearHome: () -> Unit,
    onClearWork: () -> Unit,
    onEditHome: (Rect?) -> Unit,
    onEditWork: (Rect?) -> Unit,
    onAddExtraPlace: (Rect?) -> Unit = {},
    onEditExtraPlace: (Int, Rect?) -> Unit = { _, _ -> },
    onRemoveExtraPlace: (String) -> Unit = {},
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val totalCount = 3 + extraPlaces.size
    var homeBounds by remember { mutableStateOf<Rect?>(null) }
    var workBounds by remember { mutableStateOf<Rect?>(null) }
    var addBounds by remember { mutableStateOf<Rect?>(null) }

    RowGroup {
        ListRow(
            title = s.homeLabel,
            subtitle = home?.name ?: s.setHome,
            index = 0,
            count = totalCount,
            onClick = { onEditHome(homeBounds) },
            modifier = Modifier.onGloballyPositioned { homeBounds = it.boundsInRoot() },
            leading = { SettingsIconDisc2(Icons.Rounded.Home, tint = c.signal, container = c.signalContainer) },
            trailing = home?.let {
                {
                    LiquidIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "${s.clearPlace} ${s.homeLabel}",
                        onClick = onClearHome,
                        tint = c.textSecondary,
                        size = 40.dp,
                        iconSize = 18.dp,
                    )
                }
            },
        )
        ListRow(
            title = s.workLabel,
            subtitle = work?.name ?: s.setWork,
            index = 1,
            count = totalCount,
            onClick = { onEditWork(workBounds) },
            modifier = Modifier.onGloballyPositioned { workBounds = it.boundsInRoot() },
            leading = { SettingsIconDisc2(Icons.Rounded.Work, tint = c.signal, container = c.signalContainer) },
            trailing = work?.let {
                {
                    LiquidIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "${s.clearPlace} ${s.workLabel}",
                        onClick = onClearWork,
                        tint = c.textSecondary,
                        size = 40.dp,
                        iconSize = 18.dp,
                    )
                }
            },
        )
        extraPlaces.forEachIndexed { idx, place ->
            var bounds by remember(place.id) { mutableStateOf<Rect?>(null) }
            ListRow(
                title = place.shortName,
                subtitle = place.name,
                index = 2 + idx,
                count = totalCount,
                onClick = { onEditExtraPlace(idx, bounds) },
                modifier = Modifier.onGloballyPositioned { bounds = it.boundsInRoot() },
                leading = { SettingsIconDisc2(Icons.Rounded.Place, tint = c.signal, container = c.signalContainer) },
                trailing = {
                    LiquidIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "${s.clearPlace} ${place.shortName}",
                        onClick = { onRemoveExtraPlace(place.id) },
                        tint = c.textSecondary,
                        size = 40.dp,
                        iconSize = 18.dp,
                    )
                },
            )
        }
        ListRow(
            title = ls.addPlace,
            subtitle = ls.chooseExtraPlaceHint,
            index = totalCount - 1,
            count = totalCount,
            onClick = { onAddExtraPlace(addBounds) },
            modifier = Modifier.onGloballyPositioned { addBounds = it.boundsInRoot() },
            leading = { SettingsIconDisc2(Icons.Rounded.Add, tint = c.signal, container = c.signalContainer) },
        )
    }
}

@Composable
internal fun GlassIntensityPreviewTile2(
    intensity: GlassIntensity,
    lowPower: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val frostDp = if (lowPower) 0.dp else scaleFrost(10.dp, intensity)
    val glassFill = if (lowPower) c.cardElevated else scaleTint(c.panelTint, intensity)
    val label = when (intensity) {
        GlassIntensity.CLEAR -> s.effects.glassClear
        GlassIntensity.BALANCED -> s.effects.glassBalanced
        GlassIntensity.FROSTED -> s.effects.glassFrosted
    }
    val rim = remember(c.rimLight, c.hairline) {
        Brush.verticalGradient(listOf(c.rimLight.copy(alpha = c.rimLight.alpha * 0.55f), c.hairline))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(InnerCardShape)
            .background(c.canvas)
            .border(0.75.dp, c.hairline, InnerCardShape),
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
                .border(0.75.dp, rim, Capsule)
                .padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).clip(Capsule).background(c.signal))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
            )
        }
    }
}

private fun Context.mayRunInBackground2(): Boolean =
    getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) ?: true

@Composable
internal fun rememberBackgroundLimited2(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    var limited by remember { mutableStateOf(!context.mayRunInBackground2()) }
    LifecycleResumeEffect(context) {
        limited = !context.mayRunInBackground2()
        onPauseOrDispose {}
    }
    return limited
}

@Composable
internal fun BackgroundLimitCard2(modifier: Modifier = Modifier) {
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
internal fun rememberCrashReport2(): MutableState<String?> {
    if (LocalInspectionMode.current) return remember { mutableStateOf(null) }
    val context = LocalContext.current
    return remember { mutableStateOf(CrashLog.read(context)) }
}

@Composable
internal fun CrashReportCard2(text: String, onCleared: () -> Unit, modifier: Modifier = Modifier) {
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
internal fun rememberTraces2(): MutableState<List<FieldTraceEntry>> {
    if (LocalInspectionMode.current) return remember { mutableStateOf(emptyList()) }
    val context = LocalContext.current
    val state = remember { mutableStateOf(FieldTraces.entries(context)) }
    LifecycleResumeEffect(context) {
        state.value = FieldTraces.entries(context)
        onPauseOrDispose {}
    }
    return state
}

@Composable
internal fun TracesCard2(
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
