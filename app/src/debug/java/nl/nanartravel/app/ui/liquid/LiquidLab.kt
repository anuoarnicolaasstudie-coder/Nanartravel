package nl.nanartravel.app.ui.liquid

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.motion.NanarSprings

/**
 * Debug-only interactive Liquid Glass shader tuning lab. Shows every [LiquidMaterial] preset
 * over high-contrast stripes, typography, and colour fields with live parameter sliders and a
 * red-rim debug toggle. Excluded from release builds via `src/debug/`.
 */
@Composable
fun LiquidLabScreen(modifier: Modifier = Modifier) {
    val liquidState = rememberLiquidState()
    val pressState = rememberLiquidPressState()
    val scope = rememberCoroutineScope()

    var selected by remember { mutableStateOf(LiquidMaterial.Chrome) }
    var frostDp by remember { mutableFloatStateOf(selected.frost.value) }
    var refraction by remember { mutableFloatStateOf(selected.refraction) }
    var curve by remember { mutableFloatStateOf(selected.curve) }
    var edge by remember { mutableFloatStateOf(selected.edge) }
    var saturation by remember { mutableFloatStateOf(selected.saturation) }
    var dispersion by remember { mutableFloatStateOf(selected.dispersion) }
    var debugRim by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF050507))) {
        LabBackdrop(
            modifier = Modifier
                .fillMaxSize()
                .liquefiable(liquidState),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .pointerInput(pressState) {
                        detectTapGestures(
                            onPress = { pos ->
                                pressState.setPosition(pos.x, pos.y)
                                scope.launch { pressState.strength.animateTo(1f, NanarSprings.snappyMicro()) }
                                tryAwaitRelease()
                                scope.launch { pressState.strength.animateTo(0f, NanarSprings.bouncy()) }
                            },
                        )
                    }
                    .liquid(liquidState) {
                        this.frost = frostDp.dp
                        this.refraction = refraction
                        this.curve = curve
                        this.edge = edge
                        this.saturation = saturation
                        this.dispersion = dispersion
                        this.shape = RoundedCornerShape(28.dp)
                        this.tint = Color(0xFF1C1C21).copy(alpha = 0.45f)
                        this.press = pressState
                        this.debugRim = debugRim
                    }
                    .padding(20.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Column {
                    Text(
                        text = "${selected.name} · touch for droplet",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "frost=${frostDp.toInt()}dp refr=${"%.2f".format(refraction)} curve=${"%.2f".format(curve)}",
                        color = Color(0xFFB4B4BC),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquid(liquidState) {
                        material(LiquidMaterial.Sheet)
                        shape = RoundedCornerShape(26.dp)
                        tint = Color(0xFF111114).copy(alpha = 0.78f)
                        this.debugRim = debugRim
                    }
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LiquidMaterial.entries.forEach { mat ->
                        FilterChip(
                            selected = selected == mat,
                            onClick = {
                                selected = mat
                                frostDp = mat.frost.value
                                refraction = mat.refraction
                                curve = mat.curve
                                edge = mat.edge
                                saturation = mat.saturation
                                dispersion = mat.dispersion
                            },
                            label = { Text(mat.name) },
                            shape = CircleShape,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Red rim debug", color = Color.White)
                    Switch(checked = debugRim, onCheckedChange = { debugRim = it })
                }
                LabSlider("Frost (${frostDp.toInt()} dp)", frostDp, 0f..32f) { frostDp = it }
                LabSlider("Refraction (${"%.2f".format(refraction)})", refraction, 0f..0.25f) { refraction = it }
                LabSlider("Curve (${"%.2f".format(curve)})", curve, 0f..0.5f) { curve = it }
                LabSlider("Edge (${"%.2f".format(edge)})", edge, 0f..0.3f) { edge = it }
                LabSlider("Saturation (${"%.2f".format(saturation)})", saturation, 0.8f..1.6f) { saturation = it }
                LabSlider("Dispersion (${"%.3f".format(dispersion)})", dispersion, 0f..0.1f) { dispersion = it }
            }
        }
    }
}

@Composable
private fun LabSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Text(label, color = Color(0xFFB4B4BC), style = MaterialTheme.typography.labelMedium)
    Slider(value = value, onValueChange = onChange, valueRange = range)
}

@Composable
private fun LabBackdrop(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF0055C8), Color(0xFFFFB547), Color(0xFF34D399), Color(0xFFFF6B61)),
                ),
            )
            val stripeW = 24.dp.toPx()
            var x = 0f
            var idx = 0
            while (x < size.width) {
                if (idx % 2 == 0) {
                    drawRect(Color.Black.copy(alpha = 0.35f), Offset(x, 0f), Size(stripeW, size.height))
                }
                x += stripeW
                idx++
            }
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(10) { row ->
                Text(
                    text = "UTRECHT CS · IC 3542 · SPOOR ${row + 1} · 14:28 +3",
                    color = if (row % 2 == 0) Color.White else Color.Black,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
