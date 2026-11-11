package nl.nanartravel.app.ui.planner

import nl.nanartravel.app.ui.glass.GlassDepth
import nl.nanartravel.app.ui.glass.liquidGlass
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import nl.nanartravel.app.ui.glass.LocalScreenBackdrop
import nl.nanartravel.app.ui.components.PillShape
import nl.nanartravel.app.ui.glass.glassSurface
import nl.nanartravel.app.ui.components.oneUiBouncyClickable
import nl.nanartravel.app.ui.glass.rememberBackdropState
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion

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
    val expandLabel = currentStrings.expandPlanner
    val transition = updateTransition(targetState = isCollapsed, label = "PlannerDockTransition")
    val progress by transition.animateFloat(
        transitionSpec = { spring(dampingRatio = 0.86f, stiffness = 460f) },
        label = "CollapseProgress",
    ) { collapsed -> if (collapsed) 1f else 0f }
    val cornerRadius by transition.animateDp(
        transitionSpec = { spring(dampingRatio = 0.86f, stiffness = 460f) },
        label = "DockCornerRadius",
    ) { collapsed -> if (collapsed) 36.dp else 26.dp }
    // Frosted glass over the journeys scrolling under it, like One UI's floating bars. Without a recorded screen
    // behind it (a preview, an older phone, battery saver) it falls back to the solid sheet colour.
    val backdrop = LocalScreenBackdrop.current ?: rememberBackdropState()
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(c, backdrop, shape, GlassDepth.Dock)
            .clip(shape)
            // A tap between the controls must not land on the journey under the glass.
            .pointerInput(Unit) {},
    ) {
        CompositionLocalProvider(LocalContentColor provides c.textPrimary) {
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
                        .then(
                            if (isCollapsed) {
                                Modifier.oneUiBouncyClickable(
                                    onClick = onExpandClick,
                                    shape = PillShape,
                                    pressedScale = OneUiMotion.CardPressedScale,
                                    onClickLabel = expandLabel,
                                )
                            } else {
                                Modifier
                            },
                        )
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    // Each end gets up to half the room. As one text, a long origin (the address of the GPS
                    // position) pushed the destination off the pill.
                    Text(
                        text = fromText,
                        style = MaterialTheme.typography.titleSmall,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(text = "→", style = MaterialTheme.typography.titleSmall, color = c.textSecondary)
                    Text(
                        text = toText,
                        style = MaterialTheme.typography.titleSmall,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Surface(shape = PillShape, color = c.accentContainer) {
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
