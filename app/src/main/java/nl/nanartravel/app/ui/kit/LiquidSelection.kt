package nl.nanartravel.app.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp as lerpFloat
import kotlin.math.abs
import kotlin.math.roundToInt
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.blurredCardBorder
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.motion.springFrameRate
import nl.nanartravel.app.ui.motion.tactile

/**
 * Liquid One UI switch: a [LiquidMaterial.Lens] thumb that grows on press, stretches along
 * its travel path, and drops into place with a toggle haptic.
 */
@Composable
fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val snap = shouldSnapMotion()
    val haptics = LocalHapticFeedback.current
    val envelopeHaptics = LocalEnvelopeHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val progress = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked, snap, designStyle) {
        val target = if (checked) 1f else 0f
        if (snap) {
            progress.snapTo(target)
        } else if (isBlurred) {
            progress.animateTo(target, NanarSprings.snappyMicro(designStyle))
        } else {
            progress.animateTo(target, NanarSprings.liquidBubble())
        }
    }
    val pressScale by animateFloatAsState(
        targetValue = when {
            !pressed || snap -> 1f
            isBlurred -> 1.09f
            else -> 1.15f
        },
        animationSpec = if (pressed) NanarSprings.snappyMicro(designStyle, snap) else NanarSprings.bouncy(designStyle, snap),
        label = "switchThumbPress",
    )
    val trackStretch by animateFloatAsState(
        targetValue = if (pressed && !snap && !isBlurred) 1f else 0f,
        animationSpec = if (pressed) NanarSprings.snappyMicro(designStyle, snap) else NanarSprings.bouncy(designStyle, snap),
        label = "switchTrackSquish",
    )
    val trackOff = when {
        isBlurred && c.isDark -> c.cardElevated.compositeOver(c.canvas)
        isBlurred -> c.cardElevated
        c.isDark -> Color.White.copy(alpha = 0.16f)
        else -> Color.Black.copy(alpha = 0.12f)
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val interactive = LocalLiquidInteractive.current
    val trackWidth = if (isBlurred) 50.dp else 48.dp
    val travel = if (isBlurred) 22.dp else 20.dp
    val thumbSize = 22.dp
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.42f)
            .minimumInteractiveComponentSize()
            .springFrameRate(!snap && (progress.isRunning || pressed))
            .graphicsLayer {
                val squish = if (!snap && !isBlurred && trackStretch > 0.001f) trackStretch else 0f
                scaleX = 1f + 0.03f * squish
                scaleY = 1f - 0.03f * squish
            }
            .size(width = trackWidth, height = 28.dp)
            .clip(Capsule)
            .then(
                if (interactive) {
                    Modifier.toggleable(
                        value = checked,
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Switch,
                        onValueChange = { next ->
                            val haptic = if (next) NanarHaptic.ToggleOn else NanarHaptic.ToggleOff
                            envelopeHaptics?.perform(haptic) ?: haptics.perform(haptic)
                            onCheckedChange(next)
                        },
                    )
                } else {
                    Modifier
                },
            )
            .drawBehind {
                drawRoundRect(
                    color = lerp(trackOff, c.signal, progress.value.coerceIn(0f, 1f)),
                    cornerRadius = CornerRadius(size.height / 2f),
                )
            }
            .then(if (isBlurred && !checked) Modifier.border(1.dp, c.hairline, Capsule) else Modifier)
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset {
                    val p = progress.value.coerceIn(0f, 1f)
                    val travelPx = travel.toPx()
                    val x = if (rtl) lerpFloat(travelPx, 0f, p) else lerpFloat(0f, travelPx, p)
                    IntOffset(x.roundToInt(), 0)
                }
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    if (isBlurred) {
                        scaleX = pressScale
                        scaleY = 1f
                    } else {
                        val mid = if (snap) 0f else 1f - abs(p * 2f - 1f)
                        scaleX = pressScale * (1f + 0.24f * mid)
                        scaleY = pressScale * (1f - 0.06f * mid)
                    }
                }
                .size(thumbSize)
                .then(
                    if (isBlurred) {
                        Modifier.background(Color.White, Capsule)
                    } else {
                        Modifier.liquid(null) {
                            material(LiquidMaterial.Lens)
                            shape = Capsule
                            tint = Color.White.copy(alpha = 0.92f)
                            fallbackTint = Color.White
                            innerShadow = false
                        }
                    },
                ),
        )
    }
}

/**
 * Equal-width segmented control with a [LiquidMaterial.Lens] thumb that grows on press,
 * stretches while travelling between segments, and settles with a toggle haptic.
 */
@Composable
fun <T> LiquidSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    liquidState: LiquidState? = null,
    onReselect: ((T) -> Unit)? = null,
) {
    if (options.isEmpty()) return
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val snap = shouldSnapMotion()
    val haptics = LocalHapticFeedback.current
    val envelopeHaptics = LocalEnvelopeHaptics.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)

    val thumbPos = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex, snap, designStyle) {
        val target = selectedIndex.toFloat()
        if (snap) {
            thumbPos.snapTo(target)
        } else if (isBlurred) {
            thumbPos.animateTo(target, NanarSprings.glide(designStyle))
        } else {
            thumbPos.animateTo(target, NanarSprings.liquidBubble())
        }
    }
    val pressedFlags = remember(options.size) { mutableStateListOf(*Array(options.size) { false }) }
    val anyPressed = pressedFlags.any { it }
    val thumbScale by animateFloatAsState(
        targetValue = if (anyPressed && !snap && !isBlurred) 1.04f else 1f,
        animationSpec = if (anyPressed) NanarSprings.snappyMicro(designStyle, snap) else NanarSprings.bouncy(designStyle, snap),
        label = "segmentLensScale",
    )
    val trackBg = if (isBlurred && c.isDark) c.cardElevated.compositeOver(c.canvas).copy(alpha = 0.75f) else c.cardElevated
    val trackBorder = if (isBlurred) c.blurredCardBorder else c.hairline
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .springFrameRate(!snap && (thumbPos.isRunning || anyPressed))
            .clip(Capsule)
            .background(trackBg, Capsule)
            .border(0.75.dp, trackBorder, Capsule)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / options.size
        val thumbTint = if (c.isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.88f)
        val thumbFallback = if (c.isDark) c.lensFallback else Color.White
        val thumbMod = if (isBlurred) {
            val fill = if (c.isDark) Color.White.copy(alpha = 0.14f) else Color.White
            val border = if (c.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
            Modifier
                .clip(Capsule)
                .background(fill, Capsule)
                .border(0.75.dp, border, Capsule)
        } else {
            Modifier.liquid(liquidState) {
                material(LiquidMaterial.Lens)
                shape = Capsule
                tint = thumbTint
                fallbackTint = thumbFallback
                innerShadow = liquidState != null
            }
        }
        Box(
            modifier = Modifier
                .width(segmentWidth)
                .fillMaxHeight()
                .offset {
                    val pos = if (rtl) options.lastIndex - thumbPos.value else thumbPos.value
                    IntOffset((segmentWidth.toPx() * pos).roundToInt(), 0)
                }
                .graphicsLayer {
                    val travel = if (snap || isBlurred) 0f else abs(selectedIndex - thumbPos.value).coerceIn(0f, 1f)
                    scaleX = thumbScale * (1f + 0.16f * travel)
                    scaleY = thumbScale * (1f - 0.06f * travel)
                }
                .then(thumbMod),
        )
        Row(modifier = Modifier.fillMaxSize().selectableGroup()) {
            val interactive = LocalLiquidInteractive.current
            options.forEachIndexed { index, option ->
                val isSelected = index == selectedIndex
                val segmentSource = remember { MutableInteractionSource() }
                val isSegmentPressed by segmentSource.collectIsPressedAsState()
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) c.textPrimary else c.textSecondary,
                    animationSpec = NanarSprings.calm(designStyle, snap),
                    label = "segmentTextColor",
                )
                LaunchedEffect(isSegmentPressed) { pressedFlags[index] = isSegmentPressed }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(if (interactive) Modifier.tactile(segmentSource, TactileSize.Control, haptic = null) else Modifier)
                        .clip(Capsule)
                        .then(
                            if (interactive) {
                                Modifier.selectable(
                                    selected = isSelected,
                                    interactionSource = segmentSource,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = {
                                        if (!isSelected) {
                                            envelopeHaptics?.perform(NanarHaptic.ToggleOn)
                                                ?: haptics.perform(NanarHaptic.ToggleOn)
                                            onSelect(option)
                                        } else if (onReselect != null) {
                                            envelopeHaptics?.perform(NanarHaptic.Press)
                                                ?: haptics.perform(NanarHaptic.Press)
                                            onReselect(option)
                                        }
                                    },
                                )
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label(option),
                        style = if (options.size >= 3) {
                            MaterialTheme.typography.labelMedium
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
