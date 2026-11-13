package nl.nanartravel.app.ui.journey

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.map.openGoogleMapsNavigation
import nl.nanartravel.app.ui.motion.NanarSprings

@Composable
internal fun JourneyIconDisc(
    icon: ImageVector,
    tint: Color,
    container: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 21.dp,
) {
    Box(
        modifier = modifier.size(size).clip(Capsule).background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
internal fun JourneyProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = NanarDesign.colors.cardElevated,
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(Capsule)
            .background(trackColor)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) },
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(clamped)
                .clip(Capsule)
                .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.72f), color))),
        )
    }
}

@Composable
internal fun NavigateInMapsButton(
    target: GeoPoint,
    mode: TransitMode,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val s = currentStrings
    LiquidButton(
        text = s.navigateInGoogleMaps,
        onClick = { openGoogleMapsNavigation(context, target, mode, s.noMapsApp) },
        style = LiquidButtonStyle.Signal,
        icon = Icons.Rounded.Navigation,
        modifier = modifier,
    )
}

@Composable
internal fun JourneyRollingText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
) {
    val reduced = NanarDesign.reducedMotion
    val segments = remember(text) { splitRollingSegments(text) }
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
                    transitionSpec = { rollDigitTransform(targetState > initialState, reduced) },
                    label = "journeyDigit",
                ) { shown ->
                    Text(shown, style = tabular, color = color, fontWeight = fontWeight, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private fun splitRollingSegments(text: String): List<String> {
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

private fun rollDigitTransform(upward: Boolean, reduced: Boolean): ContentTransform {
    val dir = if (upward) 1 else -1
    return (slideInVertically(NanarSprings.snappyMicro(reduced)) { dir * it / 2 } +
        fadeIn(NanarSprings.calm(reduced))) togetherWith
        (slideOutVertically(NanarSprings.snappyMicro(reduced)) { -dir * it / 2 } +
            fadeOut(NanarSprings.calm(reduced)))
}

private fun Modifier.scaleDownToFitWidth(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val overflowing = constraints.hasBoundedWidth && placeable.width > constraints.maxWidth
    val scale = if (overflowing) constraints.maxWidth / placeable.width.toFloat() else 1f
    val w = (placeable.width * scale).roundToInt()
    val h = (placeable.height * scale).roundToInt()
    layout(w, h) {
        placeable.placeWithLayer((w - placeable.width) / 2, (h - placeable.height) / 2) {
            scaleX = scale
            scaleY = scale
        }
    }
}

@Composable
internal fun InlineJourneyDisruptionCard(
    disruption: Disruption,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val severe = disruption.type.isSevere
    val bg = if (severe) c.delayRedContainer else c.amberContainer
    val fg = if (severe) c.onDelayRedContainer else c.onAmberContainer
    val iconTint = if (severe) c.delayRed else c.amber
    val icon = if (disruption.type == DisruptionType.MAINTENANCE) Icons.Rounded.Build else Icons.Rounded.WarningAmber

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(InnerCardShape)
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(15.dp))
            Text(
                text = "${s.label(disruption.type)} · ${disruption.impactedSection.trimEnd('.')}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (disruption.cause != null) {
            Text(
                text = disruption.cause.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            )
        }
        Text(
            text = "${s.expectedDurationLabel}: ${disruption.expectedDuration ?: s.durationUnknown}",
            style = MaterialTheme.typography.bodySmall,
            color = fg.copy(alpha = 0.88f),
        )
        if (!disruption.replacementBusAdvice.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.DirectionsBus, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
                Text(
                    text = "${s.replacementBusLabel}: ${disruption.replacementBusAdvice}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                )
            }
        }
    }
}
