package nl.nanartravel.app.ui.planner

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.LocalReducedMotion
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.countdown
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.relativeMoment
import nl.nanartravel.app.ui.kit.LiquidScreenMargin
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.util.hhmm

internal fun stationIcon(station: Station): ImageVector = when {
    station.isCurrentLocation -> Icons.Rounded.MyLocation
    station.isAddress -> Icons.Rounded.Place
    station.isBusStop -> Icons.Rounded.DirectionsBus
    else -> Icons.Rounded.Train
}

internal fun compactDuration(minutes: Long, hourUnit: String): String {
    val safe = minutes.coerceAtLeast(0L)
    val hours = safe / 60
    val rest = safe % 60
    return if (hours > 0) "${hours}${hourUnit} ${rest.toString().padStart(2, '0')}" else "$rest min"
}

internal fun compactLineLabel(leg: JourneyLeg, rawLine: String, dense: Boolean): String {
    val trimmed = rawLine.trim()
    if (trimmed.isEmpty()) return leg.mode.code
    val withoutMode = when (leg.mode) {
        TransitMode.BUS -> trimmed.removePrefix("Bus ").takeIf { it != trimmed && it.isNotBlank() }
        TransitMode.TRAM -> trimmed.removePrefix("Tram ").takeIf { it != trimmed && it.isNotBlank() }
        TransitMode.METRO -> trimmed.removePrefix("Metro ").takeIf { it != trimmed && it.isNotBlank() }
        else -> null
    }
    if (withoutMode != null) return withoutMode
    if (dense) {
        if (trimmed.startsWith("IC ") && trimmed.length > 3 && trimmed.substring(3).all(Char::isDigit)) return "IC"
        if (trimmed.startsWith("SPR ") && trimmed.length > 4 && trimmed.substring(4).all(Char::isDigit)) return "SPR"
    }
    return trimmed
}

internal fun plannerTimeLabel(state: PlannerUiState, s: AppStrings): String {
    val moment = state.customDateTime
    val time = if (moment == null) "${s.now} (${state.queryDateTime.hhmm()})" else s.relativeMoment(moment, state.today)
    return "${s.label(state.timeMode)}: $time"
}

/** LazyColumn item index of [journeyId] in [PlannerScreen] (including [LiquidViewingLayout]'s viewing_area header). */
internal fun plannerJourneyListIndex(state: PlannerUiState, journeyId: String): Int {
    if (state.journeys.isEmpty()) return -1
    val jIdx = state.journeys.indexOfFirst { it.id == journeyId }
    if (jIdx < 0) return -1
    var prefix = 1 // viewing_area from LiquidViewingLayout
    if (state.savedRoutes.isNotEmpty()) prefix++
    if (state.frequentRouteRecommendation != null) prefix++
    if (!state.toStation.isBlank) prefix++
    if (state.dataSource == nl.nanartravel.app.data.repository.DataSourceStatus.OFFLINE) prefix++
    prefix++ // load_earlier
    return prefix + jIdx
}

/** True when a LazyColumn item lies cleanly between top content padding (0) and bottom dock/nav clearance. */
internal fun isLazyItemUnobstructed(
    itemOffset: Int,
    itemSize: Int,
    viewportEndOffset: Int,
    afterContentPadding: Int,
): Boolean {
    val clearBottom = viewportEndOffset - afterContentPadding
    return itemSize > 0 && clearBottom > 0 && itemOffset >= 0 && itemOffset + itemSize <= clearBottom
}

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

internal fun heroCountdown(seconds: Long, s: AppStrings): String =
    if (seconds >= 60) s.duration(seconds / 60) else s.countdown(seconds)

internal fun commuteStatusText(info: NextCommuteInfo, s: AppStrings): String = when {
    info.isOffline -> s.offlineStatus
    info.delayMin > 0 && info.platformChanged -> s.delayAndPlatformChange(info.delayMin)
    info.delayMin > 0 -> s.delayOnRoute(info.delayMin)
    info.platformChanged -> s.platformChangeOnRoute
    info.disruptionTitle != null -> s.nsNotice(info.disruptionTitle)
    else -> s.noDelaysOnRoute
}

internal fun rollingSegments(text: String): List<String> {
    val segments = ArrayList<String>()
    val run = StringBuilder()
    for (ch in text) {
        if (ch.isDigit()) {
            if (run.isNotEmpty()) segments += run.toString()
            run.clear()
            segments += ch.toString()
        } else {
            run.append(ch)
        }
    }
    if (run.isNotEmpty()) segments += run.toString()
    return segments
}

@Composable
internal fun RollingDigitsText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
) {
    val reduced = shouldSnapMotion()
    val segments = remember(text) { rollingSegments(text) }
    val tabular = remember(style) { style.merge(TextStyle(fontFeatureSettings = "tnum")) }
    Row(
        modifier = modifier
            .scaleDownToFitWidth()
            .clearAndSetSemantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        segments.forEachIndexed { index, segment ->
            key(index) {
                AnimatedContent(
                    targetState = segment,
                    transitionSpec = {
                        if (reduced) {
                            fadeIn(NanarSprings.calm(true)) togetherWith fadeOut(NanarSprings.calm(true))
                        } else {
                            val dir = if (targetState > initialState) 1 else -1
                            (slideInVertically(NanarSprings.fluidMorph()) { it / 2 * dir } +
                                fadeIn(NanarSprings.calm())) togetherWith
                                (slideOutVertically(NanarSprings.fluidMorph()) { -it / 2 * dir } +
                                    fadeOut(NanarSprings.calm()))
                        }
                    },
                    label = "rollingDigit",
                ) { shown ->
                    Text(shown, style = tabular, color = color, fontWeight = fontWeight, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private fun Modifier.scaleDownToFitWidth(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val overflowing = constraints.hasBoundedWidth && placeable.width > constraints.maxWidth
    val scale = if (overflowing) constraints.maxWidth / placeable.width.toFloat() else 1f
    val width = (placeable.width * scale).roundToInt()
    val height = (placeable.height * scale).roundToInt()
    layout(width, height) {
        placeable.placeWithLayer((width - placeable.width) / 2, (height - placeable.height) / 2) {
            scaleX = scale
            scaleY = scale
        }
    }
}

@Composable
internal fun PlannerSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary),
        cursorBrush = SolidColor(c.signal),
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(Capsule)
                    .background(c.cardElevated, Capsule)
                    .border(0.75.dp, c.hairline, Capsule)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            }
        },
    )
}

internal fun Modifier.plannerFullBleed(margin: Dp = LiquidScreenMargin): Modifier = layout { measurable, constraints ->
    val extra = (margin * 2).roundToPx()
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
    layout(constraints.constrainWidth(placeable.width - extra), placeable.height) {
        placeable.place(-extra / 2, 0)
    }
}

internal fun Modifier.fadingScrollEdges(state: ScrollState, width: Dp = 24.dp): Modifier =
    plannerFadingScrollEdges(state, width)

internal fun Modifier.plannerFadingScrollEdges(state: ScrollState, width: Dp = 28.dp): Modifier =
    this then FadingScrollEdgesElement(state, width)

private data class FadingScrollEdgesElement(
    val state: ScrollState,
    val width: Dp,
) : ModifierNodeElement<FadingScrollEdgesNode>() {
    override fun create(): FadingScrollEdgesNode = FadingScrollEdgesNode(state, width)
    override fun update(node: FadingScrollEdgesNode) { node.update(state, width) }
    override fun InspectorInfo.inspectableProperties() {
        name = "plannerFadingScrollEdges"
        properties["width"] = width
    }
}

private class FadingScrollEdgesNode(
    private var state: ScrollState,
    private var width: Dp,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val startAlpha = Animatable(if (state.canScrollBackward) 1f else 0f)
    private val endAlpha = Animatable(if (state.canScrollForward) 1f else 0f)
    private val layerPaint = Paint()
    private var observeJob: Job? = null
    private var cachedWidth = Float.NaN
    private var cachedEdge = Float.NaN
    private var cachedStartAlpha = Float.NaN
    private var cachedEndAlpha = Float.NaN
    private var startBrush: Brush? = null
    private var endBrush: Brush? = null

    override fun onAttach() { startObserving() }
    override fun onDetach() { observeJob?.cancel(); observeJob = null }

    fun update(newState: ScrollState, newWidth: Dp) {
        width = newWidth
        if (state !== newState) {
            state = newState
            if (isAttached) startObserving()
        }
    }

    private fun isReduced(): Boolean =
        currentValueOf(LocalReducedMotion) || currentValueOf(LocalNanarPowerState).isLowPowerEffective

    private fun startObserving() {
        observeJob?.cancel()
        val sNow = state
        observeJob = coroutineScope.launch {
            launch {
                snapshotFlow { if (sNow.canScrollBackward) 1f else 0f }.distinctUntilChanged().collect { target ->
                    if (isReduced()) startAlpha.snapTo(target)
                    else if (startAlpha.targetValue != target) startAlpha.animateTo(target, NanarSprings.calm())
                }
            }
            snapshotFlow { if (sNow.canScrollForward) 1f else 0f }.distinctUntilChanged().collect { target ->
                if (isReduced()) endAlpha.snapTo(target)
                else if (endAlpha.targetValue != target) endAlpha.animateTo(target, NanarSprings.calm())
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val s = startAlpha.value
        val e = endAlpha.value
        if (s <= 0.001f && e <= 0.001f) { drawContent(); return }
        val edge = width.toPx().coerceAtMost(size.width / 3f)
        if (edge <= 0f) { drawContent(); return }
        if (cachedWidth != size.width || cachedEdge != edge) {
            cachedWidth = size.width; cachedEdge = edge; cachedStartAlpha = Float.NaN; cachedEndAlpha = Float.NaN
        }
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size), layerPaint)
            try {
                drawContent()
                if (e > 0.001f) {
                    val brush = endBrush?.takeIf { cachedEndAlpha == e } ?: Brush.horizontalGradient(
                        0f to Color.Black, 1f to Color.Black.copy(alpha = 1f - e),
                        startX = size.width - edge, endX = size.width,
                    ).also { endBrush = it; cachedEndAlpha = e }
                    drawRect(brush = brush, blendMode = BlendMode.DstIn)
                }
                if (s > 0.001f) {
                    val brush = startBrush?.takeIf { cachedStartAlpha == s } ?: Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 1f - s), 1f to Color.Black,
                        startX = 0f, endX = edge,
                    ).also { startBrush = it; cachedStartAlpha = s }
                    drawRect(brush = brush, blendMode = BlendMode.DstIn)
                }
            } finally {
                canvas.restore()
            }
        }
    }
}
