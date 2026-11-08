package nl.nanartravel.app.ui.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.components.OneUiButton
import nl.nanartravel.app.ui.components.OneUiButtonStyle
import nl.nanartravel.app.ui.components.PillShape
import nl.nanartravel.app.ui.components.PressableSurface
import nl.nanartravel.app.ui.components.modeIcon
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.relativeMoment
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.util.hhmm
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import nl.nanartravel.app.ui.i18n.countdown
import nl.nanartravel.app.ui.i18n.duration

/**
 * Opens the options sheet. Amber with a count when something differs from the defaults, and showing the bike when
 * the first or last stretch is not on foot, so a changed search never looks like the usual one.
 */
@Composable
internal fun OptionsPill(
    firstMile: AccessMode,
    lastMile: AccessMode,
    changedCount: Int,
    onOpenOptions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val s = currentStrings
    val tint = if (changedCount > 0) c.onAmberContainer else c.textPrimary
    PressableSurface(
        onClick = onOpenOptions,
        shape = PillShape,
        color = if (changedCount > 0) c.amberContainer else c.cardElevated,
        onClickLabel = s.optionsTitle,
        modifier = modifier.height(48.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(
                text = if (changedCount > 0) "${s.optionsTitle} · $changedCount" else s.optionsTitle,
                style = MaterialTheme.typography.labelLarge,
                color = tint,
                maxLines = 1,
                softWrap = false,
            )
            listOf(firstMile, lastMile).filter { it != AccessMode.WALK }.distinct().forEach { mode ->
                Icon(modeIcon(mode.legMode), contentDescription = s.label(mode), tint = tint, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** What a place in a search is: the GPS position, an address, a bus or tram stop, or a station. */
internal fun stationIcon(station: Station): ImageVector = when {
    station.isCurrentLocation -> Icons.Rounded.MyLocation
    station.isAddress -> Icons.Rounded.Place
    station.isBusStop -> Icons.Rounded.DirectionsBus
    else -> Icons.Rounded.Train
}

/** "Depart: Now (21:34)", "Arrive: 08:15" or "Depart: Tomorrow 08:15". */
internal fun plannerTimeLabel(state: PlannerUiState, s: AppStrings): String {
    val moment = state.customDateTime
    val time = if (moment == null) "${s.now} (${state.queryDateTime.hhmm()})" else s.relativeMoment(moment, state.today)
    return "${s.label(state.timeMode)}: $time"
}

/**
 * Seconds left until [target]. Ticks once a minute, and every second only in the last minute, so the header does
 * not redraw (and the phone does not wake the GPU) every second while the departure is still far away.
 */
@Composable
internal fun rememberSecondsUntil(target: LocalDateTime): Long {
    val seconds by produceState(initialValue = secondsUntil(target), target) {
        while (true) {
            val left = secondsUntil(target)
            value = left
            val untilNextChange = if (left > 60) (left % 60).takeIf { it > 0 } ?: 60 else 1
            delay(untilNextChange * 1_000L)
        }
    }
    return seconds
}

private fun secondsUntil(target: LocalDateTime): Long =
    Duration.between(LocalDateTime.now(), target).seconds.coerceAtLeast(0)

/** "8 min" or "1 h 5 min", and a running "00:42" only in the last minute. */
internal fun heroCountdown(seconds: Long, s: AppStrings): String =
    if (seconds >= 60) s.duration(seconds / 60) else s.countdown(seconds)

/** What the planner's header says about the next commute, in order of what matters most. */
internal fun commuteStatusText(info: NextCommuteInfo, s: AppStrings): String = when {
    info.isOffline -> s.offlineStatus
    info.delayMin > 0 && info.platformChanged -> s.delayAndPlatformChange(info.delayMin)
    info.delayMin > 0 -> s.delayOnRoute(info.delayMin)
    info.platformChanged -> s.platformChangeOnRoute
    info.disruptionTitle != null -> s.nsNotice(info.disruptionTitle)
    else -> s.noDelaysOnRoute
}

/** "Eerder" above and "Later" below the results. */
@Composable
internal fun ResultsPagerButton(
    text: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A small centred pill: paging is a side action, and a full-width bar read like another result.
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        OneUiButton(
            text = text,
            onClick = onClick,
            icon = icon,
            style = OneUiButtonStyle.Tonal,
            enabled = enabled,
        )
    }
}
