package nl.nanartravel.app.ui.kit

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
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.perform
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
    val reduced = NanarDesign.reducedMotion
    val haptics = LocalHapticFeedback.current
    val envelopeHaptics = LocalEnvelopeHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val progress = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked, reduced) {
        val target = if (checked) 1f else 0f
        if (reduced) progress.snapTo(target) else progress.animateTo(target, NanarSprings.fluidMorph())
    }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 1.15f else 1f,
        animationSpec = if (pressed) NanarSprings.snappyMicro(reduced) else NanarSprings.bouncy(reduced),
        label = "switchThumbPress",
    )
    val trackOff = if (c.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.42f)
            .minimumInteractiveComponentSize()
            .springFrameRate(progress.isRunning || pressed)
            .size(width = 48.dp, height = 28.dp)
            .clip(Capsule)
            .toggleable(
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
            .drawBehind {
                drawRoundRect(
                    color = lerp(trackOff, c.signal, progress.value.coerceIn(0f, 1f)),
                    cornerRadius = CornerRadius(size.height / 2f),
                )
            }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val travel = 20.dp
        val thumbSize = 22.dp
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
                    val mid = if (reduced) 0f else 1f - abs(p * 2f - 1f)
                    scaleX = pressScale * (1f + 0.24f * mid)
                    scaleY = pressScale * (1f - 0.06f * mid)
                }
                .size(thumbSize)
                .liquid(null) {
                    material(LiquidMaterial.Lens)
                    shape = Capsule
                    tint = Color.White.copy(alpha = 0.92f)
                    fallbackTint = Color.White
                },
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
) {
    if (options.isEmpty()) return
    val c = NanarDesign.colors
    val reduced = NanarDesign.reducedMotion
    val haptics = LocalHapticFeedback.current
    val envelopeHaptics = LocalEnvelopeHaptics.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)

    val thumbPos = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex, reduced) {
        val target = selectedIndex.toFloat()
        if (reduced) thumbPos.snapTo(target) else thumbPos.animateTo(target, NanarSprings.fluidMorph())
    }
    val pressedFlags = remember(options.size) { mutableStateListOf(*Array(options.size) { false }) }
    val anyPressed = pressedFlags.any { it }
    val thumbScale by animateFloatAsState(
        targetValue = if (anyPressed && !reduced) 1.04f else 1f,
        animationSpec = if (anyPressed) NanarSprings.snappyMicro(reduced) else NanarSprings.bouncy(reduced),
        label = "segmentLensScale",
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .springFrameRate(thumbPos.isRunning || anyPressed)
            .clip(Capsule)
            .background(c.cardElevated, Capsule)
            .border(0.75.dp, c.hairline, Capsule)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / options.size
        val thumbTint = if (c.isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.88f)
        val thumbFallback = if (c.isDark) Color(0xFF2E2E35) else Color.White
        Box(
            modifier = Modifier
                .width(segmentWidth)
                .fillMaxHeight()
                .offset {
                    val pos = if (rtl) options.lastIndex - thumbPos.value else thumbPos.value
                    IntOffset((segmentWidth.toPx() * pos).roundToInt(), 0)
                }
                .graphicsLayer {
                    val travel = if (reduced) 0f else abs(selectedIndex - thumbPos.value).coerceIn(0f, 1f)
                    scaleX = thumbScale * (1f + 0.14f * travel)
                    scaleY = thumbScale * (1f - 0.05f * travel)
                }
                .liquid(liquidState) {
                    material(LiquidMaterial.Lens)
                    shape = Capsule
                    tint = thumbTint
                    fallbackTint = thumbFallback
                },
        )
        Row(modifier = Modifier.fillMaxSize().selectableGroup()) {
            options.forEachIndexed { index, option ->
                val isSelected = index == selectedIndex
                val segmentSource = remember { MutableInteractionSource() }
                val isSegmentPressed by segmentSource.collectIsPressedAsState()
                LaunchedEffect(isSegmentPressed) { pressedFlags[index] = isSegmentPressed }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .tactile(segmentSource, TactileSize.Control, haptic = null)
                        .clip(Capsule)
                        .selectable(
                            selected = isSelected,
                            interactionSource = segmentSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = {
                                if (!isSelected) {
                                    envelopeHaptics?.perform(NanarHaptic.ToggleOn)
                                        ?: haptics.perform(NanarHaptic.ToggleOn)
                                    onSelect(option)
                                }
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
                        color = if (isSelected) c.textPrimary else c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
