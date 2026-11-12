package nl.nanartravel.app.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

private val BehindBlur = 28.dp
private const val BehindScale = 0.96f

/**
 * The app with room for sheets: [content] is everything behind them, and it follows the open sheet frame by frame,
 * blurring (Android 12+, not with low power), shrinking a little and leaving accessibility while a sheet covers it.
 * The sheets themselves are drawn on top.
 */
@Composable
fun LiquidSheetScene(
    host: LiquidSheetHost = remember { LiquidSheetHost() },
    content: @Composable BoxScope.() -> Unit,
) {
    val blur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !LocalNanarPowerState.current.isLowPowerEffective
    CompositionLocalProvider(LocalLiquidSheetHost provides host) {
        Box(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Under a full-screen page that is all the way up nothing of the app shows: draw none of it.
                        if (host.pageCovers) {
                            alpha = 0f
                            renderEffect = null
                            return@graphicsLayer
                        }
                        alpha = 1f
                        val p = host.progress
                        val scale = lerp(1f, BehindScale, p)
                        scaleX = scale
                        scaleY = scale
                        val radius = BehindBlur.toPx() * p
                        // Below half a pixel the blur is invisible; leave the layer without an effect then.
                        renderEffect = if (blur && radius >= 0.5f) {
                            BlurEffect(radius, radius, TileMode.Clamp)
                        } else {
                            null
                        }
                    }
                    .then(if (host.covering) Modifier.clearAndSetSemantics {} else Modifier),
                content = content,
            )
            val entries = host.entries.toList()
            entries.forEachIndexed { index, entry ->
                // A sheet or page with another open over it is hidden from accessibility services.
                val covered = entries.drop(index + 1).any { !it.released }
                key(entry) {
                    Box(if (covered) Modifier.clearAndSetSemantics {} else Modifier) {
                        if (entry.page != null) {
                            LiquidPageFrame(entry, host)
                        } else {
                            LiquidSheetFrame(entry, host, solid = !blur)
                        }
                    }
                }
            }
        }
    }
}
