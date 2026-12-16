package nl.nanartravel.app.ui.kit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.nanartravel.app.alerts.PlatformAlert
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.design.nanarCardShape
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.util.hhmm

private val OverlayPopOrigin = TransformOrigin(0.5f, 1f)

/** Floating amber platform-change banner (`Panel` glass) that rises above the active tab's dock. */
@Composable
fun LiquidBanner(
    alert: PlatformAlert?,
    onDismiss: () -> Unit,
    liquidState: LiquidState?,
    modifier: Modifier = Modifier,
    blendState: LiquidState? = null,
    blend: Float = 1f,
) {
    val colors = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val snap = shouldSnapMotion()
    val s = currentStrings
    val lastAlert = remember { mutableStateOf(alert) }
    SideEffect { if (alert != null) lastAlert.value = alert }

    val enter = if (isBlurred) {
        fadeIn(NanarSprings.calm(designStyle, snap)) +
            expandVertically(NanarSprings.fluidMorph(designStyle, snap), expandFrom = Alignment.Bottom, clip = false)
    } else {
        fadeIn(NanarSprings.calm(snap)) +
            scaleIn(NanarSprings.liquidBubble(snap), initialScale = if (snap) 1f else 0.88f, transformOrigin = OverlayPopOrigin) +
            expandVertically(NanarSprings.liquidBubble(snap), expandFrom = Alignment.Bottom, clip = false)
    }
    val exit = if (isBlurred) {
        fadeOut(NanarSprings.calm(designStyle, snap)) +
            shrinkVertically(NanarSprings.fluidMorph(designStyle, snap), shrinkTowards = Alignment.Bottom, clip = false)
    } else {
        fadeOut(NanarSprings.calm(snap)) +
            scaleOut(NanarSprings.liquidBubbleClose(snap), targetScale = if (snap) 1f else 0.90f, transformOrigin = OverlayPopOrigin) +
            shrinkVertically(NanarSprings.liquidBubbleClose(snap), shrinkTowards = Alignment.Bottom, clip = false)
    }

    AnimatedVisibility(
        visible = alert != null,
        enter = enter,
        exit = exit,
        modifier = modifier,
    ) {
        val shown = alert ?: lastAlert.value ?: return@AnimatedVisibility
        val glassTint = colors.amberContainer.compositeOver(colors.panelTint)
        val solidTint = colors.amberContainer.compositeOver(colors.panelFallback)
        val bannerShape = nanarCardShape()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                .animateContentSize(NanarSprings.fluidMorph(designStyle, snap))
                .liquid(liquidState) {
                    material(LiquidMaterial.Panel)
                    shape = bannerShape
                    tint = glassTint
                    fallbackTint = solidTint
                    this.blendState = blendState
                    this.blend = blend
                }
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(32.dp).background(colors.amber, Capsule),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = colors.onInk,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = s.platformChangeTitle(shown.routeLabel),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onAmberContainer,
                )
                Text(
                    text = s.platformChangeText(
                        shown.lineName,
                        shown.direction,
                        shown.time.hhmm(),
                        shown.newPlatform,
                        shown.oldPlatform,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onAmberContainer,
                )
            }
            LiquidIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = s.dismissAlert,
                onClick = onDismiss,
                tint = colors.onAmberContainer,
                size = 40.dp,
                iconSize = 20.dp,
            )
        }
    }
}

@Immutable
data class LiquidSnackbarData(
    val message: String,
    val actionLabel: String? = null,
    val isError: Boolean = false,
    val durationMs: Long = 3_500L,
)

@Stable
class LiquidSnackbarState {
    var current by mutableStateOf<LiquidSnackbarData?>(null)
        private set

    fun show(
        message: String,
        actionLabel: String? = null,
        isError: Boolean = false,
        durationMs: Long = 3_500L,
    ) {
        current = LiquidSnackbarData(message, actionLabel, isError, durationMs)
    }

    fun dismiss() {
        current = null
    }
}

@Composable
fun rememberLiquidSnackbarState(): LiquidSnackbarState = remember { LiquidSnackbarState() }

val LocalLiquidSnackbar = staticCompositionLocalOf<LiquidSnackbarState?> { null }

/** Floating `Panel` glass snackbar host replacing system `Toast`s. */
@Composable
fun LiquidSnackbar(
    state: LiquidSnackbarState,
    liquidState: LiquidState?,
    modifier: Modifier = Modifier,
    onAction: (() -> Unit)? = null,
    blendState: LiquidState? = null,
    blend: Float = 1f,
) {
    val data = state.current
    val lastData = remember { mutableStateOf(data) }
    SideEffect { if (data != null) lastData.value = data }

    LaunchedEffect(data) {
        if (data != null) {
            delay(data.durationMs)
            state.dismiss()
        }
    }

    val colors = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val snap = shouldSnapMotion()
    val ls = currentLiquidStrings
    val enter = if (isBlurred) {
        fadeIn(NanarSprings.calm(designStyle, snap)) +
            expandVertically(NanarSprings.fluidMorph(designStyle, snap), expandFrom = Alignment.Bottom, clip = false)
    } else {
        fadeIn(NanarSprings.calm(snap)) +
            scaleIn(NanarSprings.liquidBubble(snap), initialScale = if (snap) 1f else 0.88f, transformOrigin = OverlayPopOrigin) +
            expandVertically(NanarSprings.liquidBubble(snap), expandFrom = Alignment.Bottom, clip = false)
    }
    val exit = if (isBlurred) {
        fadeOut(NanarSprings.calm(designStyle, snap)) +
            shrinkVertically(NanarSprings.fluidMorph(designStyle, snap), shrinkTowards = Alignment.Bottom, clip = false)
    } else {
        fadeOut(NanarSprings.calm(snap)) +
            scaleOut(NanarSprings.liquidBubbleClose(snap), targetScale = if (snap) 1f else 0.90f, transformOrigin = OverlayPopOrigin) +
            shrinkVertically(NanarSprings.liquidBubbleClose(snap), shrinkTowards = Alignment.Bottom, clip = false)
    }
    AnimatedVisibility(
        visible = data != null,
        enter = enter,
        exit = exit,
        modifier = modifier,
    ) {
        val shown = data ?: lastData.value ?: return@AnimatedVisibility
        val glassTint = if (shown.isError) colors.delayRedContainer.compositeOver(colors.panelTint) else colors.panelTint
        val solidTint = if (shown.isError) colors.delayRedContainer.compositeOver(colors.panelFallback) else colors.panelFallback
        val textColor = if (shown.isError) colors.onDelayRedContainer else colors.textPrimary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .liquid(liquidState) {
                    material(LiquidMaterial.Panel)
                    shape = Capsule
                    tint = glassTint
                    fallbackTint = solidTint
                    this.blendState = blendState
                    this.blend = blend
                }
                .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = shown.message,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
                modifier = Modifier.weight(1f),
            )
            if (shown.actionLabel != null && onAction != null) {
                TextButton(onClick = { onAction(); state.dismiss() }) {
                    Text(shown.actionLabel, color = colors.signal, fontWeight = FontWeight.SemiBold)
                }
            }
            LiquidIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = ls.snackbarDismiss,
                onClick = state::dismiss,
                tint = textColor,
                size = 40.dp,
                iconSize = 18.dp,
            )
        }
    }
}
