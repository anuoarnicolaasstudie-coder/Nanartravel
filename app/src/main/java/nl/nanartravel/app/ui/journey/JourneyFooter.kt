package nl.nanartravel.app.ui.journey

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.alerts.ReminderPlanner
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.tripLive
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.ControlCapsule
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidPopoverHostState
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.kit.LiquidSwitch
import nl.nanartravel.app.ui.kit.LocalSheetLiquid
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.trips.JourneyTripControls
import nl.nanartravel.app.util.nlNow

@Composable
internal fun JourneyFooter(
    journey: Journey,
    trip: ScheduledTrip?,
    tripControls: JourneyTripControls,
    reminderPanelOpen: Boolean,
    onToggleReminderPanel: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
    popoverState: LiquidPopoverHostState? = null,
    now: LocalDateTime = nlNow(),
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    onActionRowHeight: ((Int) -> Unit)? = null,
) {
    val sheetLiquid = LocalSheetLiquid.current
    val upcoming = remember(journey.id, journey.arrival, now) { journey.arrival.isAfter(now) }
    val running = tripControls.activeJourneyId == journey.id
    val onToggleFavorite = remember(tripControls, journey) { { tripControls.onToggleSaved(journey) } }
    val capsuleBounds = remember { BoundsCapture() }
    val onToggleFromCapsule = remember(onToggleReminderPanel, capsuleBounds) {
        { onToggleReminderPanel(capsuleBounds.boundsInRoot()) }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp)
            .onSizeChanged { onActionRowHeight?.invoke(it.height) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (upcoming) {
            TripActionButton(
                running = running,
                journey = journey,
                tripControls = tripControls,
                sheetLiquid = sheetLiquid,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        val p = popoverState?.morphProgress?.coerceIn(0f, 1f) ?: 0f
                        if (p > 0.001f) {
                            alpha = (1f - p * 1.45f).coerceIn(0f, 1f)
                            val s = 1f - 0.06f * p
                            scaleX = s
                            scaleY = s
                        }
                    },
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        ControlCapsule(
            liquidState = sheetLiquid,
            modifier = Modifier
                .captureBounds(capsuleBounds)
                .drawWithContent {
                    if (popoverState?.ownsSource != true) drawContent()
                },
        ) {
            if (onRefresh != null && upcoming) {
                RefreshActionButton(refreshing = refreshing, onRefresh = onRefresh)
            }
            FavoriteActionButton(
                journeyId = journey.id,
                saved = trip != null,
                onToggle = onToggleFavorite,
            )
            ReminderBellButton(
                journeyId = journey.id,
                reminderMinutes = trip?.reminderMinutes,
                panelOpen = reminderPanelOpen,
                onToggle = onToggleFromCapsule,
            )
        }
    }
}

/** Non-interactive mirror of the [ControlCapsule] icon row rendered inside the morphing reminder popover. */
@Composable
internal fun JourneyFooterCapsuleSourceGhost(
    upcoming: Boolean,
    showRefresh: Boolean,
    saved: Boolean,
    hasReminder: Boolean,
    bellHighlighted: Boolean = false,
) {
    val c = NanarDesign.colors
    val bellTint = when {
        hasReminder -> c.amber
        bellHighlighted -> c.signal
        else -> c.textPrimary
    }
    Row(
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (showRefresh && upcoming) {
            LiquidIconButton(icon = Icons.Rounded.Refresh, contentDescription = null, onClick = {}, tint = c.textPrimary)
        }
        LiquidIconButton(
            icon = if (saved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = null,
            onClick = {},
            tint = if (saved) c.delayRed else c.textPrimary,
        )
        LiquidIconButton(
            icon = if (hasReminder) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
            contentDescription = null,
            onClick = {},
            tint = bellTint,
        )
    }
}

@Composable
private fun TripActionButton(
    running: Boolean,
    journey: Journey,
    tripControls: JourneyTripControls,
    sheetLiquid: LiquidState?,
    modifier: Modifier = Modifier,
) {
    val s = currentStrings
    val designStyle = NanarDesign.designStyle
    val snapMotion = shouldSnapMotion()
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    AnimatedContent(
        targetState = running,
        modifier = modifier,
        contentAlignment = Alignment.Center,
        transitionSpec = {
            val enter = fadeIn(NanarSprings.calm(designStyle, snapMotion)) +
                scaleIn(NanarSprings.fluidMorph(designStyle, snapMotion), initialScale = if (snapMotion) 1f else 0.95f)
            val exit = fadeOut(NanarSprings.calm(designStyle, snapMotion)) +
                scaleOut(NanarSprings.fluidMorph(designStyle, snapMotion), targetScale = if (snapMotion) 1f else 0.95f)
            enter togetherWith exit
        },
        label = "tripActionMorph",
    ) { isRunning ->
        LiquidButton(
            text = if (isRunning) s.stopTrip else s.startTrip,
            onClick = {
                if (isRunning) {
                    envelope?.perform(NanarHaptic.ToggleOff) ?: haptics.perform(NanarHaptic.ToggleOff)
                    tripControls.onStopTrip()
                } else {
                    envelope?.perform(NanarHaptic.Commit) ?: haptics.perform(NanarHaptic.Commit)
                    tripControls.onStartTrip(journey)
                }
            },
            style = if (isRunning) LiquidButtonStyle.Glass else LiquidButtonStyle.Ink,
            icon = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
            liquidState = sheetLiquid,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun RefreshActionButton(
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val snapMotion = shouldSnapMotion()
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(refreshing, snapMotion) {
        if (snapMotion) {
            rotation.snapTo(0f)
            return@LaunchedEffect
        }
        if (refreshing) {
            while (isActive) {
                val base = ((rotation.value % 360f) + 360f) % 360f
                rotation.snapTo(base)
                rotation.animateTo(base + 360f, tween(850, easing = LinearEasing))
            }
        } else {
            val current = rotation.value
            val target = refreshFinishTargetDegrees(current)
            val remaining = (target - current).coerceAtLeast(0f)
            if (remaining > 0.5f) {
                rotation.animateTo(target, tween(refreshFinishDurationMs(remaining), easing = FastOutSlowInEasing))
            }
            rotation.snapTo(0f)
        }
    }
    LiquidIconButton(
        icon = Icons.Rounded.Refresh,
        contentDescription = s.tripLive.refresh,
        onClick = onRefresh,
        tint = if (refreshing) c.signal else c.textPrimary,
        modifier = Modifier.graphicsLayer { rotationZ = rotation.value },
    )
}

@Composable
private fun FavoriteActionButton(
    journeyId: String,
    saved: Boolean,
    onToggle: () -> Unit,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val s = currentStrings
    val snapMotion = shouldSnapMotion()
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    val heartScale = remember { Animatable(1f) }
    var prevSaved by remember(journeyId) { mutableStateOf(saved) }
    LaunchedEffect(journeyId, saved, snapMotion, designStyle) {
        if (saved == prevSaved) {
            if (heartScale.value != 1f) heartScale.snapTo(1f)
            return@LaunchedEffect
        }
        prevSaved = saved
        if (snapMotion) {
            heartScale.snapTo(1f)
            return@LaunchedEffect
        }
        if (saved) {
            heartScale.animateTo(1.26f, NanarSprings.snappyMicro(designStyle))
            heartScale.animateTo(1f, NanarSprings.iconPop(designStyle))
        } else {
            heartScale.animateTo(0.84f, NanarSprings.snappyMicro(designStyle))
            heartScale.animateTo(1f, NanarSprings.fluidMorph(designStyle))
        }
    }
    LiquidIconButton(
        icon = if (saved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        contentDescription = if (saved) s.removeSavedTrip else s.saveTrip,
        onClick = {
            if (!saved) envelope?.perform(NanarHaptic.Commit) ?: haptics.perform(NanarHaptic.Commit)
            onToggle()
        },
        tint = if (saved) c.delayRed else c.textPrimary,
        modifier = Modifier.graphicsLayer {
            scaleX = heartScale.value
            scaleY = heartScale.value
        },
    )
}

@Composable
private fun ReminderBellButton(
    journeyId: String,
    reminderMinutes: Int?,
    panelOpen: Boolean,
    onToggle: () -> Unit,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val s = currentStrings
    val snapMotion = shouldSnapMotion()
    val hasReminder = reminderMinutes != null
    val ringAngle = remember { Animatable(0f) }
    var ringTrigger by remember { mutableIntStateOf(0) }
    var prevMinutes by remember(journeyId) { mutableStateOf(reminderMinutes) }
    LaunchedEffect(journeyId) {
        ringAngle.snapTo(0f)
    }
    LaunchedEffect(journeyId, reminderMinutes) {
        if (reminderMinutes != null && reminderMinutes != prevMinutes) ringTrigger++
        prevMinutes = reminderMinutes
    }
    LaunchedEffect(ringTrigger, snapMotion, designStyle) {
        if (ringTrigger == 0 || snapMotion) {
            ringAngle.snapTo(0f)
            return@LaunchedEffect
        }
        val peaks = BellRingOscillationDegrees
        for (i in 0 until peaks.lastIndex) {
            ringAngle.animateTo(peaks[i], tween(52, easing = FastOutSlowInEasing))
        }
        ringAngle.animateTo(0f, NanarSprings.iconPop(designStyle))
    }
    val density = LocalDensity.current
    val rimStroke = remember(density) { Stroke(width = with(density) { 1.25.dp.toPx() }) }
    val bellTint = when {
        hasReminder -> c.amber
        panelOpen -> c.signal
        else -> c.textPrimary
    }
    val haloColor by animateColorAsState(
        targetValue = if (hasReminder) c.amber else c.signal,
        animationSpec = NanarSprings.calm(designStyle, snapMotion),
        label = "bellHaloColor",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = when {
            panelOpen -> 0.24f
            hasReminder -> 0.14f
            else -> 0f
        },
        animationSpec = NanarSprings.calm(designStyle, snapMotion),
        label = "bellHaloAlpha",
    )
    val rimAlpha by animateFloatAsState(
        targetValue = if (panelOpen) 0.42f else 0f,
        animationSpec = NanarSprings.calm(designStyle, snapMotion),
        label = "bellRimAlpha",
    )
    val socketScale by animateFloatAsState(
        targetValue = if (panelOpen && !snapMotion) 0.90f else 1f,
        animationSpec = if (panelOpen) NanarSprings.snappyMicro(designStyle, snapMotion) else NanarSprings.iconPop(designStyle, snapMotion),
        label = "bellSocketScale",
    )
    val onBellClick = remember(snapMotion, onToggle) {
        {
            if (!snapMotion) ringTrigger++
            onToggle()
        }
    }
    LiquidIconButton(
        icon = if (hasReminder) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
        contentDescription = s.reminderTitle,
        onClick = onBellClick,
        tint = bellTint,
        modifier = Modifier
            .drawBehind {
                val radius = size.minDimension * 0.40f
                if (haloAlpha > 0.005f) {
                    drawCircle(haloColor.copy(alpha = haloAlpha), radius = radius)
                }
                if (rimAlpha > 0.005f) {
                    drawCircle(haloColor.copy(alpha = rimAlpha), radius = radius, style = rimStroke)
                }
            }
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0.18f)
                rotationZ = ringAngle.value
                scaleX = socketScale
                scaleY = socketScale
            },
    )
}

@Composable
internal fun JourneyReminderPanelContent(
    journey: Journey,
    trip: ScheduledTrip?,
    controls: JourneyTripControls,
    now: LocalDateTime = nlNow(),
    onClose: (() -> Unit)? = null,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val s = currentStrings
    val snapMotion = shouldSnapMotion()
    val context = LocalContext.current
    val appContainer = remember(context) { (context.applicationContext as? NanartravelApplication)?.container }
    val previewAlighting = remember { MutableStateFlow(true) }
    val alightingEnabled by (appContainer?.settings?.alightingRemindersEnabled ?: previewAlighting)
        .collectAsStateWithLifecycle()
    val available = remember(journey.id, journey.departure, now) {
        ReminderPlanner.availableLeadTimes(journey.departure, now)
    }
    val selected = trip?.reminderMinutes
    val choices = remember(available, selected) {
        listOf<Int?>(null) + ReminderPlanner.LeadTimes.filter { it in available || it == selected }
    }
    val reminderOffLabel = s.reminderOff
    val choiceLabel: (Int?) -> String = remember(reminderOffLabel) {
        { minutes -> minutes?.let { "$it min" } ?: reminderOffLabel }
    }
    val onSelectReminder: (Int?) -> Unit = remember(controls, journey) {
        { controls.onSetReminder(journey, it) }
    }
    val onToggleTransferAlerts: (Boolean) -> Unit = remember(controls, journey) {
        { controls.onSetTransferAlerts(journey, it) }
    }
    val onToggleAlighting: (Boolean) -> Unit = remember(appContainer, previewAlighting) {
        { enabled ->
            if (appContainer != null) {
                appContainer.settings.setAlightingRemindersEnabled(enabled)
                appContainer.activeTrip.onAlightingPreferenceChanged(enabled)
            } else {
                previewAlighting.value = enabled
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(s.reminderTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(
                text = if (available.isEmpty()) s.reminderTooSoonHint else s.reminderSavesTripHint,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
            )
        }
        if (onClose != null) {
            LiquidIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = s.close,
                onClick = onClose,
                tint = c.textSecondary,
                size = 38.dp,
                iconSize = 18.dp,
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    LiquidSegmented(
        options = choices,
        selected = selected,
        label = choiceLabel,
        onSelect = onSelectReminder,
    )
    AnimatedVisibility(
        visible = selected != null,
        enter = expandVertically(NanarSprings.fluidMorph(designStyle, snapMotion), expandFrom = Alignment.Top) +
            fadeIn(NanarSprings.calm(designStyle, snapMotion)),
        exit = shrinkVertically(NanarSprings.fluidMorph(designStyle, snapMotion), shrinkTowards = Alignment.Top) +
            fadeOut(NanarSprings.calm(designStyle, snapMotion)),
    ) {
        Column { ExactAlarmHint() }
    }
    if (journey.transfers > 0) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.hairline, thickness = 0.75.dp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.transferAlertsTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Text(s.transferAlertsSubtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
            LiquidSwitch(
                checked = trip?.transferAlerts == true,
                onCheckedChange = onToggleTransferAlerts,
                modifier = Modifier.semantics { contentDescription = s.transferAlertsTitle },
            )
        }
    }
    if (journey.transitLegs.isNotEmpty()) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.hairline, thickness = 0.75.dp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.tripLive.alightingRemindersTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Text(s.tripLive.alightingRemindersSubtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
            LiquidSwitch(
                checked = alightingEnabled,
                onCheckedChange = onToggleAlighting,
                modifier = Modifier.semantics { contentDescription = s.tripLive.alightingRemindersTitle },
            )
        }
    }
}

@Composable
private fun ExactAlarmHint() {
    val c = NanarDesign.colors
    val s = currentStrings
    val context = LocalContext.current
    val scheduler = (context.applicationContext as? NanartravelApplication)?.container?.reminderScheduler
    var exactAllowed by remember { mutableStateOf(scheduler?.canScheduleExact() ?: true) }
    LifecycleResumeEffect(scheduler) {
        exactAllowed = scheduler?.canScheduleExact() ?: true
        onPauseOrDispose {}
    }
    if (exactAllowed) return

    Spacer(Modifier.height(10.dp))
    Text(s.exactAlarmHint, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
    Spacer(Modifier.height(6.dp))
    LiquidButton(
        text = s.exactAlarmButton,
        onClick = {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
            )
        },
        style = LiquidButtonStyle.Glass,
        modifier = Modifier.fillMaxWidth(),
    )
}
