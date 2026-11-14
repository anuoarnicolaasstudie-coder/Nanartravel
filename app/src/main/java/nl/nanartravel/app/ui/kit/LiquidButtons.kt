package nl.nanartravel.app.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.liquid.rememberLiquidPressState
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile

/** Visual variant of [LiquidButton]. */
enum class LiquidButtonStyle {
    /** High-contrast ink capsule (white in Obsidian, black in Porcelain): one primary action per screen. */
    Ink,
    /** Glacier blue accent capsule for secondary highlighted actions. */
    Signal,
    /** Frosted [LiquidMaterial.Control] glass capsule with press bulge. */
    Glass,
    /** Borderless text/icon action. */
    Plain,
}

/** Size preset for [LiquidButton]; all sizes keep >= 48 dp touch target. */
enum class LiquidButtonSize(
    val minHeight: Dp,
    val horizontalPadding: Dp,
    val verticalPadding: Dp,
    val iconSize: Dp,
) {
    S(minHeight = 40.dp, horizontalPadding = 14.dp, verticalPadding = 8.dp, iconSize = 18.dp),
    M(minHeight = 48.dp, horizontalPadding = 20.dp, verticalPadding = 12.dp, iconSize = 20.dp),
    L(minHeight = 54.dp, horizontalPadding = 24.dp, verticalPadding = 14.dp, iconSize = 22.dp),
}

@Composable
fun LiquidButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: LiquidButtonStyle = LiquidButtonStyle.Ink,
    size: LiquidButtonSize = LiquidButtonSize.M,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    liquidState: LiquidState? = null,
    contentColor: Color = Color.Unspecified,
) {
    val c = NanarDesign.colors
    val resolvedFg = when {
        contentColor != Color.Unspecified -> contentColor
        style == LiquidButtonStyle.Ink -> c.onInk
        style == LiquidButtonStyle.Signal -> c.onSignal
        else -> c.textPrimary
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = if (style == LiquidButtonStyle.Glass) rememberLiquidPressState() else null
    val surfaceMod = when (style) {
        LiquidButtonStyle.Ink -> Modifier.clip(Capsule).background(c.ink, Capsule)
        LiquidButtonStyle.Signal -> Modifier.clip(Capsule).background(c.signal, Capsule)
        LiquidButtonStyle.Glass -> Modifier.liquid(liquidState) {
            material(LiquidMaterial.Control)
            shape = Capsule
            this.tint = c.controlTint
            fallbackTint = c.cardElevated
            press = pressState
        }
        LiquidButtonStyle.Plain -> Modifier.clip(Capsule)
    }
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.42f)
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = size.minHeight)
            .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press, liquidPress = pressState)
            .then(surfaceMod)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = size.horizontalPadding, vertical = size.verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = resolvedFg, modifier = Modifier.size(size.iconSize))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = resolvedFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Circular 48 dp icon button with optional [LiquidMaterial.Control] glass and press bulge. */
@Composable
fun LiquidIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = NanarDesign.colors.textPrimary,
    glass: Boolean = false,
    liquidState: LiquidState? = null,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
    enabled: Boolean = true,
) {
    val c = NanarDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = if (glass) rememberLiquidPressState() else null
    val surfaceMod = if (glass) {
        Modifier.liquid(liquidState) {
            material(LiquidMaterial.Control)
            shape = Capsule
            this.tint = c.controlTint
            fallbackTint = c.cardElevated
            press = pressState
        }
    } else {
        Modifier.clip(Capsule)
    }
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.38f)
            .minimumInteractiveComponentSize()
            .size(size)
            .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press, liquidPress = pressState)
            .then(surfaceMod)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}
/** Compact pill chip with >= 48 dp touch target; uses [LiquidMaterial.Control] when [liquidState] is provided. */
@Composable
fun LiquidChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = NanarDesign.colors.textSecondary,
    selected: Boolean = false,
    liquidState: LiquidState? = null,
    selectedColor: Color = NanarDesign.colors.ink,
    selectedContentColor: Color = NanarDesign.colors.onInk,
) {
    val c = NanarDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = if (liquidState != null && !selected) rememberLiquidPressState() else null
    val fg = if (selected) selectedContentColor else c.textPrimary
    val surfaceMod = when {
        selected -> Modifier.clip(Capsule).background(selectedColor, Capsule)
        liquidState != null -> Modifier.liquid(liquidState) {
            material(LiquidMaterial.Control)
            shape = Capsule
            tint = c.controlTint
            fallbackTint = c.card
            press = pressState
        }
        else -> Modifier
            .clip(Capsule)
            .background(c.card, Capsule)
            .border(0.75.dp, c.hairline, Capsule)
    }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press, liquidPress = pressState)
            .then(surfaceMod)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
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
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Semantic filter chip using signal tinted glass when selected. */
@Composable
fun LiquidFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    liquidState: LiquidState? = null,
) {
    val c = NanarDesign.colors
    LiquidChip(
        text = text,
        onClick = onClick,
        modifier = modifier,
        leadingIcon = leadingIcon,
        leadingIconTint = if (selected) c.onSignalContainer else c.textSecondary,
        selected = selected,
        liquidState = liquidState,
        selectedColor = c.signalContainer,
        selectedContentColor = c.onSignalContainer,
    )
}

/** Grouped glass capsule for floating control clusters (e.g. journey footer actions). */
@Composable
fun ControlCapsule(
    modifier: Modifier = Modifier,
    liquidState: LiquidState? = null,
    padding: PaddingValues = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val c = NanarDesign.colors
    Row(
        modifier = modifier
            .liquid(liquidState) {
                material(LiquidMaterial.Control)
                shape = Capsule
                tint = c.dockTint
                fallbackTint = c.cardElevated
            }
            .padding(padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}
