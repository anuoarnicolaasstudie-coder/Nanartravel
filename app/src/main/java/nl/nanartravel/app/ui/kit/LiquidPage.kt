package nl.nanartravel.app.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarRadii
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.liquid.blurredGlassBorderBrush
import nl.nanartravel.app.ui.motion.ContainerMorphMath
import nl.nanartravel.app.ui.motion.QuantizedRoundRectClipCache
import nl.nanartravel.app.ui.motion.SheetMorphMath
import nl.nanartravel.app.ui.motion.SheetMotion
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.motion.springFrameRate

/**
 * Full-screen in-window page (used for journey details and the live journey map).
 * Pure Compose pages ([hasPlatformMap] = false) perform a ColorOS / iOS card-to-page container
 * transform from [origin] and fly straight back into it on close or predictive back. Pages hosting
 * an external surface like GoogleMap ([hasPlatformMap] = true) use layout [offset] safely.
 */
@Composable
fun LiquidPage(
    onDismissRequest: () -> Unit,
    paneTitle: String? = null,
    origin: Rect? = null,
    originKey: Any? = null,
    originCornerRadius: Dp = NanarRadii.Card,
    sourceHandoff: Boolean = originKey != null,
    hasPlatformMap: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val host = LocalLiquidSheetHost.current
    if (host == null) {
        CompositionLocalProvider(LocalLiquidSheetDismiss provides onDismissRequest) {
            Box(Modifier.fillMaxSize(), content = content)
        }
        return
    }
    val inspection = LocalInspectionMode.current
    val density = LocalDensity.current
    val originRadiusPx = with(density) { originCornerRadius.toPx() }
    val entry = remember {
        SheetEntry().also {
            it.origin = origin
            it.originKey = if (origin != null && !origin.isEmpty) originKey else null
            it.sourceHandoff = sourceHandoff
            it.originCornerRadiusPx = originRadiusPx
            it.hasPlatformMap = hasPlatformMap
            if (inspection) host.entries.add(it)
        }
    }
    entry.page = content
    if (entry.motion?.closing != true) {
        val validOrigin = origin?.takeIf { !it.isEmpty }
        entry.origin = validOrigin
        entry.originKey = if (validOrigin != null) originKey else null
        entry.sourceHandoff = sourceHandoff && validOrigin != null && originKey != null
        entry.originCornerRadiusPx = originRadiusPx
    }
    entry.hasPlatformMap = hasPlatformMap
    entry.onDismissRequest = onDismissRequest
    entry.paneTitle = paneTitle
    DisposableEffect(host, entry) {
        if (!host.entries.contains(entry)) host.entries.add(entry)
        onDispose { entry.released = true }
    }
}

@Composable
internal fun LiquidPageFrame(entry: SheetEntry, host: LiquidSheetHost) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val scope = rememberCoroutineScope()
    val inspection = LocalInspectionMode.current
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val snapMotion = shouldSnapMotion() || inspection
    val origin = entry.origin
    val useContainerMorph = !entry.hasPlatformMap && origin != null && !origin.isEmpty && !snapMotion
    val motion = remember(entry) {
        SheetMotion(
            scope = scope,
            morphs = useContainerMorph,
            reducedMotion = snapMotion,
            usePageSprings = true,
            designStyle = designStyle,
        ) {}
    }
    SideEffect {
        motion.updateMotionMode(morphs = useContainerMorph, reducedMotion = snapMotion, designStyle = designStyle)
    }
    val gone: () -> Unit = remember(entry) { { entry.onDismissRequest() } }
    val dismiss: () -> Unit = remember(motion, gone) { { motion.close(then = gone) } }
    DisposableEffect(entry, motion) {
        entry.motion = motion
        onDispose { }
    }
    LaunchedEffect(entry.released, motion.closed) {
        if (!entry.released) return@LaunchedEffect
        if (motion.closed) host.entries.remove(entry) else motion.close()
    }
    SheetBackHandler(motion, dismiss)
    val content = entry.page ?: return
    val density = LocalDensity.current
    val clipCache = remember { QuantizedRoundRectClipCache() }
    val pageSizeRef = remember { PageSizeRef() }
    val defaultCardRadiusPx = remember(density) { with(density) { NanarRadii.Card.toPx() } }
    val originRadiusPx = if (entry.originCornerRadiusPx.isNaN()) defaultCardRadiusPx else entry.originCornerRadiusPx
    val sourceHandoff = entry.originKey != null && entry.sourceHandoff
    val rimBrush = remember(c.isDark) {
        val peak = if (c.isDark) Color.White.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.88f)
        val mid = if (c.isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.28f)
        Brush.linearGradient(0f to peak, 0.5f to mid, 1f to peak.copy(alpha = peak.alpha * 0.5f))
    }
    val rimStroke = remember(density) { Stroke(with(density) { 1.5.dp.toPx() }) }
    val blurredRimBrush = remember(c.isDark) { blurredGlassBorderBrush(c.isDark) }
    val blurredRimStroke = remember(density) { Stroke(with(density) { 1.dp.toPx() }) }
    val frameFor: (Size) -> nl.nanartravel.app.ui.motion.ContainerMorphFrame = { size ->
        if (useContainerMorph) {
            ContainerMorphMath.computePage(
                morph = motion.effectiveMorph,
                originInRoot = entry.origin,
                pageSize = size,
                originCornerRadiusPx = originRadiusPx,
                closing = motion.closing,
                sourceHandoff = sourceHandoff,
                isAnimating = motion.morph.isRunning,
            )
        } else {
            ContainerMorphMath.settled(size, 0f)
        }
    }
    val mapSurfaceVisible by remember(entry, motion, inspection) {
        derivedStateOf {
            if (!entry.hasPlatformMap || inspection) {
                true
            } else {
                // Mount only after initial full-height offset is snapped (no frame-0 flash at y=0),
                // and tear down the SurfaceView as soon as close finishes sliding past the bottom edge.
                motion.opened && !(motion.closing && motion.height > 1f && motion.offset.value >= motion.height - 2f)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if ((useContainerMorph || entry.hasPlatformMap) && !inspection) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = motion.progress
                        val settled = !motion.closing && p >= 0.999f && !motion.morph.isRunning && !motion.offset.isRunning && motion.back <= 0.001f
                        alpha = if (settled) 0f else p * if (entry.hasPlatformMap) 0.34f else 0.42f
                    }
                    .background(c.scrim),
            )
        }
        val outerBase = Modifier
            .fillMaxSize()
            .springFrameRate(!snapMotion && (motion.offset.isRunning || motion.morph.isRunning))
            .onSizeChanged { size ->
                val sz = Size(size.width.toFloat(), size.height.toFloat())
                pageSizeRef.size = sz
                // Platform maps have no alpha fade (SurfaceView cannot use graphicsLayer), so they
                // must slide the full page height rather than stopping partway at origin.top.
                val startOffset = if (useContainerMorph || entry.hasPlatformMap) {
                    sz.height
                } else {
                    SheetMorphMath.pageOriginOffsetY(origin, sz.height)
                }
                motion.measured(startOffset)
            }
        val outerModifier = if (entry.hasPlatformMap) {
            // Platform maps (GoogleMap SurfaceView) break into a blank beige canvas on some devices
            // when placed at extreme offscreen coordinates or wrapped in graphicsLayer compositing.
            outerBase
                .offset {
                    val y = if (inspection || !motion.opened) 0f else motion.offset.value + motion.back * 72.dp.toPx()
                    IntOffset(0, y.roundToInt())
                }
                .then(if (mapSurfaceVisible) Modifier.background(c.canvas) else Modifier)
                .sheetSemantics(entry.paneTitle, dismiss)
        } else {
            outerBase
                .offset {
                    if (useContainerMorph || inspection) {
                        IntOffset.Zero
                    } else {
                        val y = if (motion.opened) motion.offset.value + motion.back * 72.dp.toPx() else 100_000f
                        IntOffset(0, y.roundToInt())
                    }
                }
                .graphicsLayer {
                    if (inspection) {
                        alpha = 1f
                        return@graphicsLayer
                    }
                    if (!motion.opened) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    if (useContainerMorph) {
                        val frame = frameFor(size)
                        alpha = frame.surfaceAlpha
                        scaleX = frame.scaleX
                        scaleY = frame.scaleY
                        translationX = frame.translationX
                        translationY = frame.translationY
                        transformOrigin = if (frame.isSettled) TransformOrigin.Center else TransformOrigin(frame.pivotX, frame.pivotY)
                        if (!frame.isSettled) {
                            clip = true
                            shape = clipCache.forRect(frame.clipRect, frame.cornerRadiusPx)
                        } else {
                            clip = false
                        }
                    } else {
                        alpha = if (origin != null && !origin.isEmpty) (motion.progress / 0.25f).coerceIn(0f, 1f) else 1f
                        clip = false
                    }
                }
                .background(c.canvas)
                .sheetSemantics(entry.paneTitle, dismiss)
        }
        val innerModifier = if (entry.hasPlatformMap) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (useContainerMorph && pageSizeRef.size.width > 1f) {
                        val frame = frameFor(pageSizeRef.size)
                        alpha = frame.contentAlpha
                        scaleX = frame.contentScale
                        scaleY = frame.contentScale
                        transformOrigin = TransformOrigin(frame.pivotX, frame.pivotY)
                    }
                }
        }
        Box(modifier = outerModifier) {
            Box(modifier = innerModifier) {
                if (mapSurfaceVisible) {
                    CompositionLocalProvider(
                        LocalLiquidSheetDismiss provides dismiss,
                        LocalLiquidInteractive provides !motion.closing,
                    ) { content() }
                }
            }
            if (useContainerMorph && !lowPower) {
                Box(
                    Modifier
                        .matchParentSize()
                        .drawBehind {
                            val frame = frameFor(size)
                            if (!frame.isSettled && frame.surfaceAlpha > 0.01f) {
                                if (isBlurred) {
                                    drawRoundRect(
                                        brush = blurredRimBrush,
                                        topLeft = frame.clipRect.topLeft,
                                        size = frame.clipRect.size,
                                        cornerRadius = CornerRadius(frame.cornerRadiusPx),
                                        alpha = frame.surfaceAlpha,
                                        style = blurredRimStroke,
                                    )
                                } else {
                                    drawRoundRect(
                                        brush = rimBrush,
                                        topLeft = frame.clipRect.topLeft,
                                        size = frame.clipRect.size,
                                        cornerRadius = CornerRadius(frame.cornerRadiusPx),
                                        alpha = (0.30f + 0.45f * frame.edgeBloom) * frame.surfaceAlpha,
                                        style = rimStroke,
                                    )
                                }
                            }
                        },
                )
            }
        }
    }
}

private class PageSizeRef {
    var size: Size = Size.Zero
}
