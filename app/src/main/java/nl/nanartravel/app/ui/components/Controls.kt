package nl.nanartravel.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp as lerpFloat
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.glass.specularBorder
import nl.nanartravel.app.ui.theme.Nanar

/** Side margin of the screens: cards sit this far from the display edge. */
val ScreenMargin = 12.dp

/**
 * Lets a horizontally scrolling row reach the display edges despite the list's side margin, so
 * chips scroll off-screen instead of being cut at an invisible line. Pair it with an inner
 * `padding(horizontal = ScreenMargin)` to keep the first chip aligned with the cards.
 */
fun Modifier.fullBleed(margin: Dp = ScreenMargin): Modifier = layout { measurable, constraints ->
    val extra = (margin * 2).roundToPx()
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
    layout(constraints.constrainWidth(placeable.width - extra), placeable.height) {
        placeable.place(-extra / 2, 0)
    }
}

/**
 * Subtle frosted-glass fill + specular hairline border for interactive capsules and badges so they
 * read as translucent layered surfaces rather than flat solid blocks.
 */
@Composable
fun Modifier.frostedCapsule(color: Color, shape: Shape): Modifier {
    if (color == Color.Transparent) return this.clip(shape)
    val c = Nanar.colors
    val topColor = color.copy(alpha = color.alpha * 0.72f)
    val fillBrush = Brush.verticalGradient(listOf(topColor, color))
    val borderBrush = Brush.verticalGradient(
        listOf(c.glassStroke, c.glassStroke.copy(alpha = c.glassStroke.alpha * 0.28f)),
    )
    return this
        .clip(shape)
        .background(fillBrush, shape)
        .border(width = 0.75.dp, brush = borderBrush, shape = shape)
}

/**
 * A control made of glass: the tinted capsule, with an edge that catches the moving light all glass shares instead of
 * a fixed one, so buttons read as one family with the bar, the dock and the sheets. A naked icon has no edge.
 */
@Composable
fun Modifier.glassControl(color: Color, shape: Shape): Modifier {
    if (color == Color.Transparent) return this.clip(shape)
    val c = Nanar.colors
    val fillBrush = Brush.verticalGradient(listOf(color.copy(alpha = color.alpha * 0.72f), color))
    return this
        .clip(shape)
        .background(fillBrush, shape)
        .specularBorder(c, shape, width = 0.75.dp)
}

/** Base of every One UI button: a glass shape that gives under the finger and lights up where it is touched. */
@Composable
fun PressableSurface(
    onClick: () -> Unit,
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = Role.Button,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .oneUiBouncy(interactionSource)
            .glassControl(color, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                onClickLabel = onClickLabel,
                role = role,
                onClick = onClick,
            ),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Circular icon button. Without a [container] it is One UI's naked action icon; with one it is a
 * tonal button.
 */
@Composable
fun OneUiIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Nanar.colors.textPrimary,
    container: Color = Color.Transparent,
    // 48 dp is the smallest comfortable touch target.
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
    iconModifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    PressableSurface(
        onClick = onClick,
        shape = PillShape,
        color = container,
        enabled = enabled,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.35f)
            .size(size),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = iconModifier.size(iconSize),
        )
    }
}

enum class OneUiButtonStyle { Primary, Tonal, Amber }

/** Capsule button with an optional leading icon. */
@Composable
fun OneUiButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: OneUiButtonStyle = OneUiButtonStyle.Primary,
    enabled: Boolean = true,
) {
    val c = Nanar.colors
    val container = when (style) {
        OneUiButtonStyle.Primary -> c.accent
        OneUiButtonStyle.Tonal -> c.cardElevated
        OneUiButtonStyle.Amber -> c.amberContainer
    }
    val contentColor = when (style) {
        OneUiButtonStyle.Primary -> c.onAccent
        OneUiButtonStyle.Tonal -> c.textPrimary
        OneUiButtonStyle.Amber -> c.onAmberContainer
    }
    PressableSurface(
        onClick = onClick,
        shape = PillShape,
        color = container,
        enabled = enabled,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .defaultMinSize(minHeight = 48.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Selectable filter or shortcut chip. */
@Composable
fun OneUiChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = Nanar.colors.textSecondary,
    selectedColor: Color = Nanar.colors.accent,
    selectedContentColor: Color = Nanar.colors.onAccent,
) {
    val c = Nanar.colors
    PressableSurface(
        onClick = onClick,
        shape = PillShape,
        color = if (selected) selectedColor else c.card,
        // Looks 40 dp tall, but takes touches over 48 dp.
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .semantics { this.selected = selected },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) selectedContentColor else leadingIconTint,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) selectedContentColor else c.textPrimary,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Equal-width segments with a thumb that slides between them. */
@Composable
fun <T> OneUiSegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    val thumbPosition by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "segmentThumb",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .frostedCapsule(c.cardElevated, PillShape)
            .padding(3.dp)
            .drawBehind {
                val segment = size.width / options.size
                val position = if (layoutDirection == LayoutDirection.Rtl) options.lastIndex - thumbPosition else thumbPosition
                val topLeft = Offset(segment * position, 0f)
                val thumbSize = Size(segment, size.height)
                val radius = CornerRadius(size.height / 2f)
                drawRoundRect(
                    color = Color.Black.copy(alpha = if (c.isDark) 0.22f else 0.06f),
                    topLeft = Offset(topLeft.x, topLeft.y + 1.dp.toPx()),
                    size = thumbSize,
                    cornerRadius = radius,
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            c.segmentThumb.copy(alpha = (c.segmentThumb.alpha * 1.08f).coerceAtMost(1f)),
                            c.segmentThumb.copy(alpha = c.segmentThumb.alpha * 0.82f),
                        ),
                    ),
                    topLeft = topLeft,
                    size = thumbSize,
                    cornerRadius = radius,
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(c.glassStroke, c.glassStroke.copy(alpha = c.glassStroke.alpha * 0.3f)),
                    ),
                    topLeft = topLeft,
                    size = thumbSize,
                    cornerRadius = radius,
                    style = Stroke(width = 0.75.dp.toPx()),
                )
            }
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = index == selectedIndex
            val segmentSource = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .oneUiBouncy(segmentSource)
                    .clip(PillShape)
                    .selectable(
                        selected = isSelected,
                        interactionSource = segmentSource,
                        indication = LocalIndication.current,
                        role = Role.RadioButton,
                        onClick = { onSelect(option) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) c.textPrimary else c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One UI switch: a small white thumb in a pill that turns accent-coloured when on. */
@Composable
fun OneUiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 700f),
        label = "switchThumb",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .oneUiBouncy(
                interactionSource,
                haptic = if (checked) NanarHaptic.ToggleOff else NanarHaptic.ToggleOn,
            )
            .size(width = 46.dp, height = 26.dp)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .drawBehind {
                drawRoundRect(
                    color = lerp(c.switchTrackOff, c.accent, progress.coerceIn(0f, 1f)),
                    cornerRadius = CornerRadius(size.height / 2f),
                )
                val radius = size.height / 2f - 3.dp.toPx()
                val start = size.height / 2f
                val end = size.width - size.height / 2f
                val x = if (layoutDirection == LayoutDirection.Rtl) {
                    lerpFloat(end, start, progress)
                } else {
                    lerpFloat(start, end, progress)
                }
                drawCircle(
                    color = Color.Black.copy(alpha = 0.14f),
                    radius = radius + 0.5.dp.toPx(),
                    center = Offset(x, size.height / 2f + 0.75.dp.toPx()),
                )
                drawCircle(color = Color.White, radius = radius, center = Offset(x, size.height / 2f))
            },
    )
}

/** Icon on a tinted disc, the leading element of One UI list rows. */
@Composable
fun IconDisc(
    icon: ImageVector,
    tint: Color,
    container: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 21.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(PillShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Small grey label above a group of cards. */
@Composable
fun OneUiSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
) {
    val c = Nanar.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = c.textSecondary,
            maxLines = 1,
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall,
                color = c.textTertiary,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Capsule search field, as used by One UI's floating search bars. */
@Composable
fun OneUiSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary),
        cursorBrush = SolidColor(c.accent),
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(PillShape)
                    .background(c.cardElevated)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = c.textSecondary,
                    modifier = Modifier.size(22.dp),
                )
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

/** Rounded progress bar, like the battery level in One UI's device care. */
@Composable
fun OneUiProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = Nanar.colors.cardElevated,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(PillShape)
            .background(trackColor)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) },
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .clip(PillShape)
                .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.72f), color))),
        )
    }
}

/** Placeholder card for an empty list. */
@Composable
fun OneUiEmptyCard(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    SquircleCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconDisc(icon = icon, tint = c.textSecondary, container = c.cardElevated, size = 48.dp, iconSize = 24.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
