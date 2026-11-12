package nl.nanartravel.app.ui.components

import nl.nanartravel.app.ui.motion.changeRipple
import nl.nanartravel.app.ui.motion.NanarSprings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.perform
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Subway
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Tram
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.onBrandColorFor
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion
import nl.nanartravel.app.ui.theme.oneUiRollTransition

fun modeIcon(mode: TransitMode): ImageVector = when (mode) {
    TransitMode.INTERCITY, TransitMode.SPRINTER -> Icons.Rounded.Train
    TransitMode.METRO -> Icons.Rounded.Subway
    TransitMode.TRAM -> Icons.Rounded.Tram
    TransitMode.BUS -> Icons.Rounded.DirectionsBus
    TransitMode.WALK -> Icons.AutoMirrored.Rounded.DirectionsWalk
    TransitMode.BIKE -> Icons.AutoMirrored.Rounded.DirectionsBike
}

/** Operator/line badge: NS yellow "IC"/"SPR", U-OV red "12", Hermes blue "401", or the feed's own [routeColor]. */
@Composable
fun OperatorBadge(
    operator: Operator,
    mode: TransitMode,
    label: String,
    modifier: Modifier = Modifier,
    showOperatorName: Boolean = false,
    routeColor: Long? = null,
) {
    val bg = Color(routeColor ?: operator.brandColor).copy(alpha = 0.88f)
    val fg = Color(routeColor?.let(::onBrandColorFor) ?: operator.onBrandColor)
    Row(
        modifier = modifier
            .frostedCapsule(bg, ChipShape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(modeIcon(mode), contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
        Text(
            text = if (showOperatorName) "${operator.displayName} $label".trim() else label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Platform badge; when changed it turns amber, shows the old platform struck through, and flips on a real live change. */
@Composable
fun PlatformBadge(
    mode: TransitMode,
    platform: String,
    plannedPlatform: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val c = Nanar.colors
    val s = currentStrings
    val haptics = LocalHapticFeedback.current
    val changed = plannedPlatform != null && plannedPlatform != platform
    // The badge's colour and width follow a change instead of jumping, and a ring spreads out from it once.
    val bg by animateColorAsState(if (changed) c.amberContainer else c.cardElevated, NanarSprings.calm(), "platformBg")
    val fg by animateColorAsState(if (changed) c.onAmberContainer else c.textPrimary, NanarSprings.calm(), "platformFg")

    var previousPlatform by remember { mutableStateOf(platform) }
    val flipAngle = remember { Animatable(0f) }
    LaunchedEffect(platform) {
        if (previousPlatform != platform) {
            previousPlatform = platform
            haptics.perform(NanarHaptic.Alert)
            flipAngle.snapTo(-92f)
            delay(65)
            haptics.perform(NanarHaptic.Press)
            flipAngle.animateTo(0f, OneUiMotion.bounce())
        }
    }

    Row(
        modifier = modifier
            .changeRipple(platform, c.amber)
            .animateContentSize(NanarSprings.fluidMorph())
            .frostedCapsule(bg, ChipShape)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics {
                contentDescription = if (changed) {
                    s.platformChangedFrom(s.platformLabel(mode, platform), plannedPlatform.orEmpty())
                } else {
                    s.platformLabel(mode, platform)
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (changed) {
            Icon(Icons.Rounded.WarningAmber, null, tint = c.amber, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = if (compact) platform else s.platformLabel(mode, platform),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.graphicsLayer {
                rotationX = flipAngle.value
                cameraDistance = 10f * density
            },
        )
        if (changed) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = plannedPlatform.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = 0.6f),
                textDecoration = TextDecoration.LineThrough,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Red "+3 min" delay indicator; renders nothing for on-time services unless [showOnTime]. */
@Composable
fun DelayChip(delayMin: Int, modifier: Modifier = Modifier, showOnTime: Boolean = false) {
    val c = Nanar.colors
    val s = currentStrings
    AnimatedContent(
        targetState = delayMin.coerceAtLeast(0),
        transitionSpec = { oneUiRollTransition(upward = targetState > initialState) },
        label = "delayChip",
        modifier = modifier,
    ) { shownDelay ->
        val late = shownDelay > 0
        // A minute or two is normal on a bus. Red is kept for delays that change plans.
        val minor = late && shownDelay <= MINOR_DELAY_MINUTES
        if (late || showOnTime) {
            Text(
                text = if (late) "+$shownDelay min" else s.onTime,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = when {
                    minor -> c.onAmberContainer
                    late -> c.delayRed
                    else -> c.onTime
                },
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .frostedCapsule(
                        when {
                            minor -> c.amberContainer
                            late -> c.delayRedContainer
                            else -> c.onTimeContainer
                        },
                        ChipShape,
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

/** Up to this many minutes late is shown in amber, beyond it in red. */
const val MINOR_DELAY_MINUTES = 3

/** Crowd indicator: 1–3 filled person icons (rustig / gemiddeld / druk). Without a forecast it shows nothing. */
@Composable
fun CrowdIndicator(level: CrowdLevel?, modifier: Modifier = Modifier, showLabel: Boolean = false) {
    if (level == null) return
    val c = Nanar.colors
    val s = currentStrings
    val tint = when (level) {
        CrowdLevel.QUIET -> c.onTime
        CrowdLevel.MEDIUM -> c.amber
        CrowdLevel.BUSY -> c.delayRed
    }
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = "${s.crowdLabel}: ${s.label(level)}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { i ->
            Icon(
                Icons.Rounded.Person,
                contentDescription = null,
                tint = if (i < level.persons) tint else c.textTertiary.copy(alpha = 0.35f),
                modifier = Modifier.size(15.dp),
            )
        }
        if (showLabel) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = s.label(level),
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Status capsule for viewing areas. All-clear is a neutral glass capsule with a green check, so that
 * the tinted amber and red capsules stand out when something actually needs attention.
 */
@Composable
fun StatusBadge(text: String, ok: Boolean, modifier: Modifier = Modifier, severe: Boolean = false) {
    val c = Nanar.colors
    val iconTint = when {
        ok -> c.onTime
        severe -> c.delayRed
        else -> c.amber
    }
    val textColor = when {
        ok -> c.textPrimary
        severe -> c.delayRed
        else -> c.onAmberContainer
    }
    val background = when {
        ok -> c.glassTint
        severe -> c.delayRedContainer
        else -> c.amberContainer
    }
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(background)
            .then(if (ok) Modifier.border(0.75.dp, c.glassStroke, PillShape) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/** Small "Live NS" status pill shown in the Viewing Area header when connected to live feed. */
@Composable
fun DataSourcePill(status: nl.nanartravel.app.data.repository.DataSourceStatus, modifier: Modifier = Modifier) {
    if (!status.isLive) return
    val c = Nanar.colors
    val bg = c.onTimeContainer
    val fg = c.onTime
    Row(
        modifier = modifier
            .frostedCapsule(bg, PillShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Spacer(
            modifier = Modifier
                .size(6.dp)
                .liveTransitPulse(color = fg)
                .clip(PillShape)
                .background(fg),
        )
        Text(
            text = status.labelNl,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
        )
    }
}
