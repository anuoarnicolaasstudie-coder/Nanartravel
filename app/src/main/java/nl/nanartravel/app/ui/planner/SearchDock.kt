package nl.nanartravel.app.ui.planner

import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar

/**
 * Single persistent bottom container that physically morphs its corner radius and bounds between the expanded
 * "Van / Naar" planner card and the compact pill using critically damped spring physics and non-overlapping crossfade phases.
 */
@Composable
fun SmoothPlannerBottomDock(
    isCollapsed: Boolean,
    onExpandClick: () -> Unit,
    compactContent: @Composable () -> Unit,
    expandedContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val transition = updateTransition(targetState = isCollapsed, label = "PlannerDockTransition")
    val progress by transition.animateFloat(
        transitionSpec = { spring(dampingRatio = 0.86f, stiffness = 460f) },
        label = "CollapseProgress",
    ) { collapsed -> if (collapsed) 1f else 0f }
    val cornerRadius by transition.animateDp(
        transitionSpec = { spring(dampingRatio = 0.86f, stiffness = 460f) },
        label = "DockCornerRadius",
    ) { collapsed -> if (collapsed) 36.dp else 26.dp }
    val borderStroke = remember(c.glassStroke) {
        BorderStroke(
            width = 0.75.dp,
            brush = Brush.verticalGradient(
                listOf(c.glassStroke, c.glassStroke.copy(alpha = c.glassStroke.alpha * 0.3f)),
            ),
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = c.sheetSolid,
        contentColor = c.textPrimary,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = borderStroke,
    ) {
        Layout(
            content = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = (1f - (progress * 2.4f)).coerceIn(0f, 1f)
                            scaleX = 1f - (0.04f * progress)
                            scaleY = 1f - (0.04f * progress)
                        },
                ) {
                    expandedContent()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = isCollapsed, onClick = onExpandClick)
                        .graphicsLayer {
                            alpha = ((progress - 0.50f) * 2.0f).coerceIn(0f, 1f)
                        },
                ) {
                    compactContent()
                }
            },
        ) { measurables, constraints ->
            val looseConstraints = constraints.copy(minHeight = 0)
            val expandedPlaceable = measurables[0].measure(looseConstraints)
            val compactPlaceable = measurables[1].measure(looseConstraints)
            val currentHeight = lerp(
                start = expandedPlaceable.height,
                stop = compactPlaceable.height,
                fraction = progress,
            ).coerceAtLeast(0)
            layout(constraints.maxWidth, currentHeight) {
                if (progress < 0.55f) {
                    expandedPlaceable.placeRelative(0, 0)
                }
                if (progress > 0.45f) {
                    compactPlaceable.placeRelative(0, 0)
                }
            }
        }
    }
}

@Composable
fun MorphingPlannerBottomBar(
    isCompact: Boolean,
    fromText: String,
    toText: String,
    departureLabel: String,
    onExpandRequest: () -> Unit,
    expandedCardContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val s = currentStrings
    SmoothPlannerBottomDock(
        isCollapsed = isCompact,
        onExpandClick = onExpandRequest,
        expandedContent = expandedCardContent,
        modifier = modifier,
        compactContent = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = s.expandPlanner,
                        tint = c.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "$fromText → $toText",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Surface(shape = RoundedCornerShape(50), color = c.accentContainer) {
                    Text(
                        text = departureLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accent,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        },
    )
}
