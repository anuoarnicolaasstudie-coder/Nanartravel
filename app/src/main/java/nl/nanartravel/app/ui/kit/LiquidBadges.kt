package nl.nanartravel.app.ui.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Subway
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Tram
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.onBrandColorFor
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.DutchTransitBrand
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.blurredCardBorder
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.design.nanarChipShape
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.motion.LocalAmbientClock
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.changeRipple
import nl.nanartravel.app.ui.motion.perform

const val MINOR_DELAY_MINUTES = 3

fun modeIcon(mode: TransitMode): ImageVector = when (mode) {
    TransitMode.INTERCITY, TransitMode.SPRINTER -> Icons.Rounded.Train
    TransitMode.METRO -> Icons.Rounded.Subway
    TransitMode.TRAM -> Icons.Rounded.Tram
    TransitMode.BUS -> Icons.Rounded.DirectionsBus
    TransitMode.WALK -> Icons.AutoMirrored.Rounded.DirectionsWalk
    TransitMode.BIKE -> Icons.AutoMirrored.Rounded.DirectionsBike
}

internal fun Modifier.squircleSurface(bg: Color, border: Color, shape: Shape): Modifier =
    this then SquircleSurfaceElement(bg, border, shape)

private data class SquircleSurfaceElement(
    val bg: Color,
    val border: Color,
    val shape: Shape,
) : ModifierNodeElement<SquircleSurfaceNode>() {
    override fun create() = SquircleSurfaceNode(bg, border, shape)

    override fun update(node: SquircleSurfaceNode) {
        if (node.bg != bg || node.border != border || node.shape != shape) {
            node.bg = bg
            node.border = border
            node.shape = shape
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "squircleSurface"
    }
}

private class SquircleSurfaceNode(
    var bg: Color,
    var border: Color,
    var shape: Shape,
) : Modifier.Node(), DrawModifierNode {
    private var cachedOutline: Outline? = null
    private var cachedSize = Size.Unspecified
    private var cachedDir: LayoutDirection? = null
    private var cachedShape: Shape? = null
    private var cachedDensity = Float.NaN
    private var cachedStroke: Stroke? = null

    override fun ContentDrawScope.draw() {
        val out = cachedOutline?.takeIf {
            cachedSize == size && cachedDir == layoutDirection && cachedShape == shape && cachedDensity == density
        } ?: shape.createOutline(size, layoutDirection, this).also {
            cachedOutline = it
            cachedSize = size
            cachedDir = layoutDirection
            cachedShape = shape
        }
        val stroke = cachedStroke?.takeIf { cachedDensity == density }
            ?: Stroke(width = 0.75.dp.toPx()).also {
                cachedStroke = it
                cachedDensity = density
            }
        drawOutline(out, bg)
        if (border.alpha > 0.001f) drawOutline(out, border, style = stroke)
        drawContent()
    }
}

internal class LiveChangeTracker<T>(private var key: Any?, private var value: T) {
    var hasChanged: Boolean = false
        private set

    fun peek(newKey: Any?, newValue: T): Boolean = when {
        newKey == null || key != newKey -> false
        value != newValue -> true
        else -> hasChanged
    }

    fun update(newKey: Any?, newValue: T): Boolean {
        if (newKey == null || key != newKey) {
            key = newKey
            value = newValue
            hasChanged = false
        } else if (value != newValue) {
            value = newValue
            hasChanged = true
        }
        return hasChanged
    }
}

@Composable
private fun Modifier.badgeSurface(
    bg: Color,
    shape: Shape,
    border: Color = NanarDesign.colors.hairline,
): Modifier = squircleSurface(bg, border, shape)

/** Operator/line badge keeping real operator liveries (NS yellow, U-OV red, feed routeColor). */
@Composable
fun OperatorBadge(
    operator: Operator,
    mode: TransitMode,
    label: String,
    modifier: Modifier = Modifier,
    showOperatorName: Boolean = false,
    routeColor: Long? = null,
) {
    val (rawBg, rawFg) = when {
        operator == Operator.NS || mode.isTrain && (routeColor == null || routeColor == DutchTransitBrand.NS_YELLOW_ARGB) ->
            DutchTransitBrand.NsYellow to DutchTransitBrand.NsNavy
        routeColor == DutchTransitBrand.REGIONAL_BUS_BLUE_ARGB ->
            DutchTransitBrand.RegionalBusBlue to DutchTransitBrand.White
        routeColor == DutchTransitBrand.REGIONAL_BUS_GREEN_ARGB ->
            DutchTransitBrand.RegionalBusGreen to DutchTransitBrand.White
        else ->
            Color(routeColor ?: operator.brandColor) to Color(routeColor?.let(::onBrandColorFor) ?: operator.onBrandColor)
    }
    val bg = rawBg.copy(alpha = 0.90f)
    val fg = rawFg
    Row(
        modifier = modifier.badgeSurface(bg, ChipShape).padding(horizontal = 8.dp, vertical = 4.dp),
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

/** Platform badge with amber change highlight, split-flap flip, [changeRipple], and haptics. */
@Composable
fun PlatformBadge(
    mode: TransitMode,
    platform: String,
    plannedPlatform: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    changeKey: Any? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val changed = plannedPlatform != null && plannedPlatform != platform
    val tracker = remember { LiveChangeTracker(changeKey, platform) }
    val hasLiveChange = changeKey != null && tracker.peek(changeKey, platform)
    SideEffect { tracker.update(changeKey, platform) }
    val badgeText = if (compact) platform else s.platformLabel(mode, platform)
    val a11y = if (changed) {
        s.platformChangedFrom(s.platformLabel(mode, platform), plannedPlatform.orEmpty())
    } else {
        s.platformLabel(mode, platform)
    }
    if (hasLiveChange) {
        LivePlatformBadge(
            platform = platform,
            plannedPlatform = plannedPlatform,
            badgeText = badgeText,
            changed = changed,
            a11y = a11y,
            modifier = modifier,
        )
        return
    }
    val bg = if (changed) c.amberContainer else c.cardElevated
    val fg = if (changed) c.onAmberContainer else c.textPrimary
    Row(
        modifier = modifier
            .badgeSurface(bg, ChipShape)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics { contentDescription = a11y },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (changed) {
            Icon(Icons.Rounded.WarningAmber, null, tint = c.amber, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text = badgeText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, softWrap = false)
        if (changed) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = plannedPlatform.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = 0.65f),
                textDecoration = TextDecoration.LineThrough,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun LivePlatformBadge(
    platform: String,
    plannedPlatform: String?,
    badgeText: String,
    changed: Boolean,
    a11y: String,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val reduced = NanarDesign.reducedMotion
    val haptics = LocalHapticFeedback.current
    val envelopeHaptics = LocalEnvelopeHaptics.current
    val bg by animateColorAsState(if (changed) c.amberContainer else c.cardElevated, NanarSprings.calm(designStyle, reduced), label = "pBg")
    val fg by animateColorAsState(if (changed) c.onAmberContainer else c.textPrimary, NanarSprings.calm(designStyle, reduced), label = "pFg")
    val currentReduced by rememberUpdatedState(reduced)
    val flipAngle = remember { Animatable(0f) }
    LaunchedEffect(platform, designStyle) {
        if (!currentReduced) {
            envelopeHaptics?.perform(NanarHaptic.Alert) ?: haptics.perform(NanarHaptic.Alert)
            flipAngle.snapTo(-92f)
            delay(65)
            haptics.perform(NanarHaptic.Press)
            flipAngle.animateTo(0f, NanarSprings.bouncy(designStyle))
        }
    }
    Row(
        modifier = modifier
            .changeRipple(platform, c.amber, fireOnFirst = true)
            .animateContentSize(NanarSprings.fluidMorph(designStyle, reduced))
            .badgeSurface(bg, ChipShape)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics { contentDescription = a11y },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (changed) {
            Icon(Icons.Rounded.WarningAmber, null, tint = c.amber, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = badgeText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.graphicsLayer { rotationX = flipAngle.value; cameraDistance = 10f * density },
        )
        if (changed) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = plannedPlatform.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = 0.65f),
                textDecoration = TextDecoration.LineThrough,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Delay chip (`-2 min` / `+4 min` / `On time` / `Partially live` / `Scheduled`). */
@Composable
fun DelayChip(
    delayMin: Int,
    modifier: Modifier = Modifier,
    showOnTime: Boolean = false,
    changeKey: Any? = null,
    isRealTime: Boolean = true,
    allRealTime: Boolean = isRealTime,
) {
    val shownDelay = delayMin
    val tracker = remember { LiveChangeTracker(changeKey, shownDelay) }
    val hasLiveChange = changeKey != null && tracker.peek(changeKey, shownDelay)
    SideEffect { tracker.update(changeKey, shownDelay) }
    if (shownDelay == 0 && !showOnTime) return
    val reduced = NanarDesign.reducedMotion
    val designStyle = NanarDesign.designStyle
    if (!hasLiveChange) {
        DelayChipText(shownDelay, isRealTime, allRealTime, modifier)
    } else {
        AnimatedContent(
            targetState = Triple(shownDelay, isRealTime, allRealTime),
            transitionSpec = {
                if (reduced) fadeIn(snap()) togetherWith fadeOut(snap())
                else fadeIn(NanarSprings.calm(designStyle)) togetherWith fadeOut(NanarSprings.calm(designStyle))
            },
            label = "delayChip",
            modifier = modifier,
        ) { (delay, realTime, allLive) -> DelayChipText(delay, realTime, allLive) }
    }
}

@Composable
private fun DelayChipText(
    delay: Int,
    isRealTime: Boolean = true,
    allRealTime: Boolean = isRealTime,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val early = delay < 0
    val late = delay > 0
    val minor = late && delay <= MINOR_DELAY_MINUTES
    val bg = when {
        early -> DutchTransitBrand.StatusDisruption.copy(alpha = 0.18f)
        minor -> DutchTransitBrand.StatusDelay.copy(alpha = 0.18f)
        late -> DutchTransitBrand.StatusDisruption.copy(alpha = 0.18f)
        !isRealTime || !allRealTime -> c.cardElevated
        else -> DutchTransitBrand.StatusOnTime.copy(alpha = 0.18f)
    }
    val fg = when {
        early -> DutchTransitBrand.StatusDisruption
        minor -> DutchTransitBrand.StatusDelay
        late -> DutchTransitBrand.StatusDisruption
        !isRealTime || !allRealTime -> c.textSecondary
        else -> DutchTransitBrand.StatusOnTime
    }
    Text(
        text = when {
            early -> s.earlyShort(delay)
            late -> "+$delay min"
            !isRealTime -> ls.scheduledOnlyLabel
            !allRealTime -> ls.partialRealTimeLabel
            else -> s.onTime
        },
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = fg,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.badgeSurface(bg, ChipShape).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** Crowd indicator: 1–3 filled person icons. */
@Composable
fun CrowdIndicator(level: CrowdLevel?, modifier: Modifier = Modifier, showLabel: Boolean = false) {
    if (level == null) return
    val c = NanarDesign.colors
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
            Text(text = s.label(level), style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1, softWrap = false)
        }
    }
}

/** Status capsule for viewing areas: neutral glass when clear, muted when scheduled-only, amber/red tinted on disruptions. */
@Composable
fun StatusBadge(
    text: String,
    ok: Boolean,
    modifier: Modifier = Modifier,
    severe: Boolean = false,
    neutral: Boolean = false,
) {
    val c = NanarDesign.colors
    val isBlurred = NanarDesign.designStyle.isBlurredGlass
    val icon = when {
        neutral -> Icons.Rounded.Schedule
        ok -> Icons.Rounded.CheckCircle
        else -> Icons.Rounded.WarningAmber
    }
    val iconTint = when {
        neutral -> c.textSecondary
        ok -> DutchTransitBrand.StatusOnTime
        severe -> DutchTransitBrand.StatusDisruption
        else -> DutchTransitBrand.StatusDelay
    }
    val textColor = when {
        neutral -> c.textSecondary
        ok -> c.textPrimary
        severe -> DutchTransitBrand.StatusDisruption
        else -> DutchTransitBrand.StatusDelay
    }
    val background = when {
        neutral -> c.cardElevated
        ok -> c.controlTint
        severe -> DutchTransitBrand.StatusDisruption.copy(alpha = 0.18f)
        else -> DutchTransitBrand.StatusDelay.copy(alpha = 0.18f)
    }
    val border = when {
        !isBlurred -> c.hairline
        neutral || ok -> c.blurredCardBorder
        else -> iconTint.copy(alpha = 0.22f)
    }
    Row(
        modifier = modifier.badgeSurface(background, Capsule, border).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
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
/** Small live-source pill with a stepped breathing dot on [LocalAmbientClock]. */
@Composable
fun DataSourcePill(status: DataSourceStatus, modifier: Modifier = Modifier) {
    if (!status.isLive) return
    val c = NanarDesign.colors
    val isBlurred = NanarDesign.designStyle.isBlurredGlass
    val clock = LocalAmbientClock.current
    val still = LocalNanarPowerState.current.isLowPowerEffective || NanarDesign.reducedMotion || LocalInspectionMode.current
    if (!still) {
        DisposableEffect(clock) {
            val unsub = clock.subscribe()
            onDispose { unsub() }
        }
    }
    val border = if (isBlurred) c.onOnTimeContainer.copy(alpha = 0.22f) else c.hairline
    Row(
        modifier = modifier.badgeSurface(c.onTimeContainer, Capsule, border).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Spacer(
            modifier = Modifier
                .size(6.dp)
                .drawBehind {
                    if (!still && clock.running) {
                        val p = clock.steppedPhase(1400, 14)
                        drawCircle(c.onTime.copy(alpha = (1f - p) * 0.45f), radius = (size.minDimension / 2f) * (1f + p * 0.65f))
                    }
                }
                .clip(Capsule)
                .background(c.onTime),
        )
        Text(text = status.labelNl, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = c.onOnTimeContainer, maxLines = 1)
    }
}

/** Shimmer placeholder shape; rests statically in low-power, reduced-motion, or preview mode. */
@Composable
fun LiquidSkeleton(modifier: Modifier = Modifier, shape: Shape = Capsule, accent: Boolean = false) {
    val c = NanarDesign.colors
    val still = LocalInspectionMode.current || NanarDesign.reducedMotion || LocalNanarPowerState.current.isLowPowerEffective
    val alpha = if (still) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "liquidSkeleton")
        val a by transition.animateFloat(
            initialValue = 0.30f,
            targetValue = 0.72f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "skeletonAlpha",
        )
        a
    }
    val base = if (accent) c.signalContainer else c.cardElevated
    Box(modifier = modifier.clip(shape).background(base.copy(alpha = (base.alpha * alpha * 1.4f).coerceIn(0.08f, 0.85f))))
}

/** Journey-shaped skeleton card while live data loads. */
@Composable
fun LiquidSkeletonCard(modifier: Modifier = Modifier) {
    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            LiquidSkeleton(Modifier.width(128.dp).height(20.dp))
            LiquidSkeleton(Modifier.width(58.dp).height(22.dp), accent = true)
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LiquidSkeleton(Modifier.weight(0.55f).height(6.dp), accent = true)
            LiquidSkeleton(Modifier.weight(0.45f).height(6.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidSkeleton(Modifier.width(74.dp).height(18.dp))
            LiquidSkeleton(Modifier.width(56.dp).height(18.dp))
        }
    }
}

/** Placeholder card for empty lists with optional retry/primary action. */
@Composable
fun LiquidEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = NanarDesign.colors
    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(48.dp).clip(Capsule).background(c.cardElevated), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
            }
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, textAlign = TextAlign.Center)
            Text(message, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) {
                LiquidButton(text = actionLabel, onClick = onAction, style = LiquidButtonStyle.Signal, size = LiquidButtonSize.S, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
