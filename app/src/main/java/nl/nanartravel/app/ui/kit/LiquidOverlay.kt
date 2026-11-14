package nl.nanartravel.app.ui.kit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.nanartravel.app.alerts.PlatformAlert
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.CardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.util.hhmm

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
    val s = currentStrings
    val lastAlert = remember { mutableStateOf(alert) }
    SideEffect { if (alert != null) lastAlert.value = alert }

    AnimatedVisibility(
        visible = alert != null,
        enter = fadeIn(NanarSprings.calm()) +
            expandVertically(NanarSprings.fluidMorph(), expandFrom = Alignment.Bottom, clip = false),
        exit = fadeOut(NanarSprings.calm()) +
            shrinkVertically(NanarSprings.fluidMorph(), shrinkTowards = Alignment.Bottom, clip = false),
        modifier = modifier,
    ) {
        val shown = alert ?: lastAlert.value ?: return@AnimatedVisibility
        val glassTint = colors.amberContainer.compositeOver(colors.panelTint)
        val solidTint = colors.amberContainer.compositeOver(colors.panelTint.copy(alpha = 0.96f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                .animateContentSize(NanarSprings.fluidMorph())
                .liquid(liquidState) {
                    material(LiquidMaterial.Panel)
                    shape = CardShape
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
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = s.dismissAlert,
                    tint = colors.onAmberContainer,
                )
            }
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
    val ls = currentLiquidStrings
    AnimatedVisibility(
        visible = data != null,
        enter = fadeIn(NanarSprings.calm()) +
            expandVertically(NanarSprings.fluidMorph(), expandFrom = Alignment.Bottom, clip = false),
        exit = fadeOut(NanarSprings.calm()) +
            shrinkVertically(NanarSprings.fluidMorph(), shrinkTowards = Alignment.Bottom, clip = false),
        modifier = modifier,
    ) {
        val shown = data ?: lastData.value ?: return@AnimatedVisibility
        val glassTint = if (shown.isError) colors.delayRedContainer.compositeOver(colors.panelTint) else colors.panelTint
        val textColor = if (shown.isError) colors.onDelayRedContainer else colors.textPrimary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .liquid(liquidState) {
                    material(LiquidMaterial.Panel)
                    shape = Capsule
                    tint = glassTint
                    fallbackTint = glassTint.copy(alpha = 0.95f)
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
            IconButton(onClick = state::dismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = ls.snackbarDismiss,
                    tint = textColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
