package nl.nanartravel.app.ui.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarDesignColors
import nl.nanartravel.app.ui.design.blurredCardBorder
import nl.nanartravel.app.ui.design.blurredSolidInkBg
import nl.nanartravel.app.ui.design.blurredSolidInkFg
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidPressState
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.LocalGlassIntensity
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.liquid.rememberLiquidPressState
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.shouldSnapMotion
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
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val intensity = LocalGlassIntensity.current
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val snap = shouldSnapMotion()
    val targetFg = when {
        contentColor != Color.Unspecified -> contentColor
        style == LiquidButtonStyle.Ink && isBlurred -> c.blurredSolidInkFg
        style == LiquidButtonStyle.Ink -> c.onInk
        style == LiquidButtonStyle.Signal -> c.onSignal
        else -> c.textPrimary
    }
    val resolvedFg by animateColorAsState(targetFg, NanarSprings.calm(designStyle, snap), label = "btnFg")
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = if (!isBlurred && (style == LiquidButtonStyle.Glass || style == LiquidButtonStyle.Ink)) rememberLiquidPressState() else null
    val surfaceMod = when (style) {
        LiquidButtonStyle.Ink -> if (isBlurred) {
            Modifier.clip(Capsule).background(c.blurredSolidInkBg, Capsule)
        } else {
            Modifier.smokedInkGlass(
                colors = c,
                intensity = intensity,
                liquidState = liquidState,
                pressState = pressState,
                castShadow = size != LiquidButtonSize.S,
                lowPower = lowPower,
            )
        }
        LiquidButtonStyle.Signal -> if (isBlurred) {
            Modifier.clip(Capsule).background(c.signal, Capsule)
        } else {
            Modifier
                .clip(Capsule)
                .background(c.signal, Capsule)
                .then(if (lowPower) Modifier else Modifier.background(SignalSheen, Capsule))
                .border(0.75.dp, Color.White.copy(alpha = 0.28f), Capsule)
        }
        LiquidButtonStyle.Glass -> Modifier.liquid(liquidState) {
            material(LiquidMaterial.Control)
            shape = Capsule
            this.tint = c.controlTint
            fallbackTint = c.dockFallback
            press = pressState
        }
        LiquidButtonStyle.Plain -> Modifier.clip(Capsule)
    }
    val interactive = LocalLiquidInteractive.current
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.42f)
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = size.minHeight)
            .then(
                if (interactive) {
                    Modifier.tactile(interactionSource, TactileSize.Control, NanarHaptic.Press, liquidPress = pressState)
                } else {
                    Modifier
                },
            )
            .then(surfaceMod)
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = size.horizontalPadding, vertical = size.verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) {
                AnimatedContent(
                    targetState = icon,
                    transitionSpec = {
                        (fadeIn(NanarSprings.calm(designStyle, snap)) +
                            scaleIn(NanarSprings.snappyMicro(designStyle, snap), initialScale = if (snap) 1f else 0.82f)) togetherWith
                            (fadeOut(NanarSprings.calm(designStyle, snap)) +
                                scaleOut(NanarSprings.snappyMicro(designStyle, snap), targetScale = if (snap) 1f else 0.82f))
                    },
                    label = "btnIcon",
                ) { activeIcon ->
                    Icon(activeIcon, contentDescription = null, tint = resolvedFg, modifier = Modifier.size(size.iconSize))
                }
            }
            AnimatedContent(
                targetState = text,
                transitionSpec = { fadeIn(NanarSprings.calm(designStyle, snap)) togetherWith fadeOut(NanarSprings.calm(designStyle, snap)) },
                contentAlignment = Alignment.Center,
                label = "btnText",
            ) { activeText ->
                Text(
                    text = activeText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = resolvedFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
    val designStyle = NanarDesign.designStyle
    val snap = shouldSnapMotion()
    val animatedTint by animateColorAsState(tint, NanarSprings.calm(designStyle, snap), label = "iconBtnTint")
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = if (glass && !designStyle.isBlurredGlass) rememberLiquidPressState() else null
    val surfaceMod = if (glass) {
        Modifier.liquid(liquidState) {
            material(LiquidMaterial.Control)
            shape = Capsule
            this.tint = c.controlTint
            fallbackTint = c.dockFallback
            press = pressState
        }
    } else {
        Modifier.clip(Capsule)
    }
    val interactive = LocalLiquidInteractive.current
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.38f)
            .minimumInteractiveComponentSize()
            .size(size)
            .then(
                if (interactive) {
                    Modifier.tactile(interactionSource, TactileSize.Control, NanarHaptic.Press, liquidPress = pressState)
                } else {
                    Modifier
                },
            )
            .then(surfaceMod)
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = icon,
            transitionSpec = {
                (fadeIn(NanarSprings.calm(designStyle, snap)) +
                    scaleIn(NanarSprings.snappyMicro(designStyle, snap), initialScale = if (snap) 1f else 0.84f)) togetherWith
                    (fadeOut(NanarSprings.calm(designStyle, snap)) +
                        scaleOut(NanarSprings.snappyMicro(designStyle, snap), targetScale = if (snap) 1f else 0.84f))
            },
            contentAlignment = Alignment.Center,
            label = "iconBtnGlyph",
        ) { activeIcon ->
            Icon(activeIcon, contentDescription = contentDescription, tint = animatedTint, modifier = Modifier.size(iconSize))
        }
    }
}
internal val LocalInsideLiquidGlass = staticCompositionLocalOf { false }
internal val LocalLiquidInteractive = staticCompositionLocalOf { true }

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
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val intensity = LocalGlassIntensity.current
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val snap = shouldSnapMotion()
    val useSmokedInk = selected && selectedColor == c.ink
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = if (!isBlurred && (liquidState != null || useSmokedInk)) rememberLiquidPressState() else null
    val resolvedSelectedFg = if (isBlurred && useSmokedInk) c.blurredSolidInkFg else selectedContentColor
    val resolvedSelectedBg = if (isBlurred && useSmokedInk) c.blurredSolidInkBg else selectedColor
    val fg by animateColorAsState(if (selected) resolvedSelectedFg else c.textPrimary, NanarSprings.calm(designStyle, snap), label = "chipFg")
    val iconTint by animateColorAsState(
        if (selected) resolvedSelectedFg else leadingIconTint,
        NanarSprings.calm(designStyle, snap),
        label = "chipIconTint",
    )
    val chipBg = when {
        isBlurred && c.isDark -> c.cardElevated.compositeOver(c.canvas).copy(alpha = 0.72f)
        LocalInsideLiquidGlass.current -> c.cardElevated
        else -> c.card
    }
    val animatedBg by animateColorAsState(
        if (selected) resolvedSelectedBg else chipBg,
        NanarSprings.calm(designStyle, snap),
        label = "chipBg",
    )
    val targetBorder = when {
        isBlurred && selected && !useSmokedInk -> c.signal.copy(alpha = 0.48f)
        isBlurred -> c.blurredCardBorder
        selected -> c.signal.copy(alpha = 0.28f)
        else -> c.hairline
    }
    val animatedBorder by animateColorAsState(
        targetBorder,
        NanarSprings.calm(designStyle, snap),
        label = "chipBorder",
    )
    val iconScale = remember { Animatable(1f) }
    var wasSelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected, snap, designStyle) {
        if (selected && !wasSelected && !snap) {
            iconScale.snapTo(if (isBlurred) 0.90f else 0.84f)
            iconScale.animateTo(1f, NanarSprings.iconPop(designStyle))
        } else if (snap && iconScale.value != 1f) {
            iconScale.snapTo(1f)
        }
        wasSelected = selected
    }
    val surfaceMod = when {
        useSmokedInk && isBlurred -> Modifier
            .clip(Capsule)
            .background(c.blurredSolidInkBg, Capsule)
        useSmokedInk -> Modifier.smokedInkGlass(
            colors = c,
            intensity = intensity,
            liquidState = liquidState,
            pressState = pressState,
            castShadow = false,
            lowPower = lowPower,
        )
        selected -> Modifier
            .clip(Capsule)
            .background(animatedBg, Capsule)
            .border(if (isBlurred) 1.dp else 0.75.dp, animatedBorder, Capsule)
        liquidState != null -> Modifier.liquid(liquidState) {
            material(LiquidMaterial.Control)
            shape = Capsule
            tint = c.controlTint
            fallbackTint = c.dockFallback
            press = pressState
        }
        else -> Modifier
            .clip(Capsule)
            .background(animatedBg, Capsule)
            .border(0.75.dp, animatedBorder, Capsule)
    }
    val interactive = LocalLiquidInteractive.current
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .then(
                if (interactive) {
                    Modifier.tactile(interactionSource, TactileSize.Control, NanarHaptic.Press, liquidPress = pressState)
                } else {
                    Modifier
                },
            )
            .then(surfaceMod)
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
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
                    tint = iconTint,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer {
                            val s = iconScale.value
                            scaleX = s
                            scaleY = s
                        },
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
                fallbackTint = c.dockFallback
            }
            .padding(padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

internal fun smokedInkEffectiveAlpha(
    isDark: Boolean,
    intensity: GlassIntensity,
    hasBackdrop: Boolean,
): Float = if (isDark) {
    when (intensity) {
        GlassIntensity.CLEAR -> if (hasBackdrop) 0.72f else 0.76f
        GlassIntensity.BALANCED -> if (hasBackdrop) 0.78f else 0.82f
        GlassIntensity.FROSTED -> if (hasBackdrop) 0.86f else 0.88f
    }
} else {
    when (intensity) {
        GlassIntensity.CLEAR -> if (hasBackdrop) 0.56f else 0.65f
        GlassIntensity.BALANCED -> if (hasBackdrop) 0.64f else 0.70f
        GlassIntensity.FROSTED -> if (hasBackdrop) 0.74f else 0.78f
    }
}

internal fun smokedInkTint(
    ink: Color,
    isDark: Boolean,
    intensity: GlassIntensity,
    hasBackdrop: Boolean,
): Color {
    val target = smokedInkEffectiveAlpha(isDark, intensity, hasBackdrop)
    val base = if (isDark) Color(0xFFF2F5FA) else ink
    val preScaled = (target / intensity.tintScale).coerceIn(0f, 0.95f)
    return base.copy(alpha = preScaled)
}

internal fun smokedInkFallback(ink: Color, isDark: Boolean): Color =
    (if (isDark) Color(0xFFF2F5FA) else ink).copy(alpha = 1f)

private val SignalSheen = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.16f),
    0.55f to Color.Transparent,
)
private val DarkInkSheen = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.22f),
    0.48f to Color.White.copy(alpha = 0.04f),
    1f to Color.Transparent,
)
private val LightInkSheen = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.16f),
    0.48f to Color.White.copy(alpha = 0.03f),
    1f to Color.Transparent,
)

private fun Modifier.smokedInkGlass(
    colors: NanarDesignColors,
    intensity: GlassIntensity,
    liquidState: LiquidState?,
    pressState: LiquidPressState?,
    castShadow: Boolean,
    lowPower: Boolean = false,
): Modifier {
    val sheen = if (colors.isDark) DarkInkSheen else LightInkSheen
    val base = this
        .liquid(liquidState) {
            material(LiquidMaterial.Control)
            shape = Capsule
            tint = smokedInkTint(colors.ink, colors.isDark, intensity, hasBackdrop = liquidState != null)
            fallbackTint = smokedInkFallback(colors.ink, colors.isDark)
            if (liquidState != null) {
                lumaRange = if (colors.isDark) 0.65f..1.0f else 0.0f..0.38f
            }
            dropShadow = castShadow
            press = pressState
        }
        .clip(Capsule)
    return if (lowPower) base else base.background(sheen, Capsule)
}
