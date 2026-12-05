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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.kit.LiquidNavBar
import nl.nanartravel.app.ui.kit.LiquidTab
import nl.nanartravel.app.ui.motion.NanarSprings

private enum class LiquidLabPage { LAB, NAV_BENCH }

/**
 * Debug-only interactive Liquid Glass shader tuning lab and Nav Bar contrast/transition bench.
 * Excluded from release builds via `src/debug/`.
 */
@Composable
fun LiquidLabScreen(
    modifier: Modifier = Modifier,
    appearanceMode: AppearanceMode? = null,
    onAppearanceModeChange: ((AppearanceMode) -> Unit)? = null,
) {
    var localTheme by remember { mutableStateOf(appearanceMode ?: AppearanceMode.DARK_AMOLED) }
    val effectiveTheme = if (onAppearanceModeChange != null && appearanceMode != null) appearanceMode else localTheme
    val setTheme: (AppearanceMode) -> Unit = { next ->
        localTheme = next
        onAppearanceModeChange?.invoke(next)
    }
    if (onAppearanceModeChange == null) {
        NanarDesignTheme(appearanceMode = effectiveTheme) {
            LiquidLabBody(modifier, effectiveTheme, setTheme)
        }
    } else {
        LiquidLabBody(modifier, effectiveTheme, setTheme)
    }
}

@Composable
private fun LiquidLabBody(
    modifier: Modifier,
    appearanceMode: AppearanceMode,
    onAppearanceModeChange: (AppearanceMode) -> Unit,
) {
    val colors = NanarDesign.colors
    var page by remember { mutableStateOf(LiquidLabPage.LAB) }
    var autoCycleTabs by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().background(colors.canvas)) {
        LabTopControls(
            page = page,
            onSelectPage = { page = it },
            isDark = appearanceMode == AppearanceMode.DARK_AMOLED,
            onToggleTheme = {
                onAppearanceModeChange(
                    if (appearanceMode == AppearanceMode.DARK_AMOLED) AppearanceMode.LIGHT else AppearanceMode.DARK_AMOLED,
                )
            },
            autoCycleTabs = autoCycleTabs,
            onToggleAutoCycle = { autoCycleTabs = !autoCycleTabs },
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (page) {
                LiquidLabPage.LAB -> ShaderLabContent(Modifier.fillMaxSize())
                LiquidLabPage.NAV_BENCH -> NavBarBenchContent(autoCycleTabs, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun LabTopControls(
    page: LiquidLabPage,
    onSelectPage: (LiquidLabPage) -> Unit,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    autoCycleTabs: Boolean,
    onToggleAutoCycle: () -> Unit,
) {
    val colors = NanarDesign.colors
    Column(modifier = Modifier.fillMaxWidth().background(colors.canvas).statusBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = page == LiquidLabPage.LAB,
                onClick = { onSelectPage(LiquidLabPage.LAB) },
                label = { Text("Lab") },
                shape = CircleShape,
            )
            FilterChip(
                selected = page == LiquidLabPage.NAV_BENCH,
                onClick = { onSelectPage(LiquidLabPage.NAV_BENCH) },
                label = { Text("Nav bar bench") },
                shape = CircleShape,
            )
            FilterChip(
                selected = !isDark,
                onClick = onToggleTheme,
                label = { Text(if (isDark) "Obsidian" else "Porcelain") },
                shape = CircleShape,
            )
            if (page == LiquidLabPage.NAV_BENCH) {
                FilterChip(
                    selected = autoCycleTabs,
                    onClick = onToggleAutoCycle,
                    label = { Text("Auto 600ms") },
                    shape = CircleShape,
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.hairline))
    }
}

@Composable
private fun ShaderLabContent(modifier: Modifier = Modifier) {
    val colors = NanarDesign.colors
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

    Box(modifier = modifier.fillMaxSize().background(colors.canvas)) {
        LabBackdrop(
            modifier = Modifier
                .fillMaxSize()
                .liquefiable(liquidState),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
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
                        this.tint = colors.panelTint
                        this.press = pressState
                        this.debugRim = debugRim
                    }
                    .padding(20.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Column {
                    Text(
                        text = "${selected.name} · touch for droplet",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "frost=${frostDp.toInt()}dp refr=${"%.2f".format(refraction)} curve=${"%.2f".format(curve)}",
                        color = colors.textSecondary,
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
                        tint = colors.sheetTintFull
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
                    Text("Red rim debug", color = colors.textPrimary)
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
    Text(label, color = NanarDesign.colors.textSecondary, style = MaterialTheme.typography.labelMedium)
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

@Composable
private fun NavBarBenchContent(
    autoCycleTabs: Boolean,
    modifier: Modifier = Modifier,
) {
    val labLiquidState = rememberLiquidState()
    var currentTab by remember { mutableStateOf(LiquidTab.PLANNER) }
    LaunchedEffect(autoCycleTabs) {
        if (!autoCycleTabs) return@LaunchedEffect
        val tabs = LiquidTab.entries
        while (true) {
            delay(600L)
            currentTab = tabs[(tabs.indexOf(currentTab) + 1) % tabs.size]
        }
    }

    Box(modifier = modifier) {
        NavBarBenchBackdrop(
            modifier = Modifier
                .fillMaxSize()
                .liquefiable(labLiquidState)
                .verticalScroll(rememberScrollState()),
        )
        LiquidNavBar(
            currentTab = currentTab,
            savedAlertCount = 2,
            onSelectTab = { currentTab = it },
            liquidState = labLiquidState,
            showAddRoute = currentTab == LiquidTab.SAVED,
            onAddRoute = {},
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun NavBarBenchBackdrop(modifier: Modifier = Modifier) {
    val nsYellow = Color(0xFFFFC917)
    val nsNavy = Color(0xFF003082)
    val disruptionRed = Color(0xFFE0241B)
    Column(modifier = modifier) {
        BenchSolidBand(nsYellow, nsNavy, "NS GEEL #FFC917", "IC 3542 · UTRECHT CS · SPOOR 5B · 14:28")
        BenchSolidBand(disruptionRed, Color.White, "DISRUPTION #E0241B", "Geen treinen door wisselstoring · +15 min")
        BenchSolidBand(Color(0xFF08090C), Color.White, "WHITE TEXT ON DARK", "SPOOR 12A · AMSTERDAM CENTRAAL · +4")
        BenchSolidBand(Color.White, Color.Black, "DARK TEXT ON LIGHT", "SPR 6450 · DEN HAAG CS · VERTREK 14:35")
        BenchStripeBand(vertical = true, modifier = Modifier.fillMaxWidth().height(150.dp))
        BenchSplitBand(Color.White, Color.Black, "PURE WHITE\n#FFFFFF", Color.Black, "PURE BLACK\n#000000", Color.White)
        BenchSplitBand(nsYellow, nsNavy, "NS YELLOW\n#FFC917", disruptionRed, "STORING\n#E0241B", Color.White)
        BenchStripeBand(vertical = false, modifier = Modifier.fillMaxWidth().height(140.dp))
        BenchSolidBand(Color.Black, Color.White, "PURE BLACK #000000", "IC DIRECT · ROTTERDAM CS · SPOOR 3")
        BenchSolidBand(nsYellow, nsNavy, "NS GEEL #FFC917", "SCROLL END TEST · CHECK LEESBAARHEID")
        BenchSolidBand(disruptionRed, Color.White, "DISRUPTION #E0241B", "EXTRA CLEARANCE BEHIND NAV BAR")
        Spacer(modifier = Modifier.fillMaxWidth().height(140.dp).background(Color.White))
    }
}

@Composable
private fun BenchSolidBand(
    bg: Color,
    fg: Color,
    title: String,
    subtitle: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth().height(128.dp).background(bg).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = title, color = fg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(text = subtitle, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BenchSplitBand(
    leftBg: Color,
    leftFg: Color,
    leftLabel: String,
    rightBg: Color,
    rightLabel: String,
    rightFg: Color,
) {
    Row(modifier = Modifier.fillMaxWidth().height(136.dp)) {
        Box(
            modifier = Modifier.weight(1f).fillMaxHeight().background(leftBg).padding(16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text = leftLabel, color = leftFg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            modifier = Modifier.weight(1f).fillMaxHeight().background(rightBg).padding(16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text = rightLabel, color = rightFg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BenchStripeBand(
    vertical: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val step = 18.dp.toPx()
        var pos = 0f
        var idx = 0
        val limit = if (vertical) size.width else size.height
        while (pos < limit) {
            val stripeColor = if (idx % 2 == 0) Color.Black else Color.White
            val topLeft = if (vertical) Offset(pos, 0f) else Offset(0f, pos)
            val rectSize = if (vertical) Size(step, size.height) else Size(size.width, step)
            drawRect(color = stripeColor, topLeft = topLeft, size = rectSize)
            pos += step
            idx++
        }
    }
}
