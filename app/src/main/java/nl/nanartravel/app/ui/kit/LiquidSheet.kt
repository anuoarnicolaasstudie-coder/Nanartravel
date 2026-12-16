package nl.nanartravel.app.ui.kit

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.design.BlurredSheetShape
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarRadii
import nl.nanartravel.app.ui.design.SheetShape
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.design.nanarSheetShape
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.blurredGlassBorderBrush
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.motion.ContainerMorphMath
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.QuantizedRoundRectClipCache
import nl.nanartravel.app.ui.motion.SheetMotion
import nl.nanartravel.app.ui.motion.nestedScroll
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.motion.springFrameRate

internal val SheetMargin = 8.dp
internal val SheetHandleHeight = 24.dp
private val SheetTopGap = 24.dp
private val TopEdgeDepth = 20.dp
private val FooterFade = 18.dp
private val FooterGap = 12.dp
private val DefaultFooterHeight = 80.dp

/** Room a sheet's floating handle and footer take. Apply inside scrolling content via [sheetInsets]. */
@Immutable
data class SheetInsets(val top: Dp, val bottom: Dp)

val LocalSheetInsets = compositionLocalOf { SheetInsets(0.dp, 0.dp) }

/** Adds top/bottom inset room inside a sheet's scroll container for the floating handle and footer. */
fun Modifier.sheetInsets(): Modifier = composed {
    val insets = LocalSheetInsets.current
    padding(top = insets.top, bottom = insets.bottom)
}

/**
 * Floating One UI liquid glass sheet in the app's root portal ([LocalLiquidSheetHost]).
 * Falls back to a Material 3 [ModalBottomSheet] when [LocalLiquidSheetHost] is null (e.g. standalone previews).
 */
@Composable
fun LiquidSheet(
    onDismissRequest: () -> Unit,
    paneTitle: String? = null,
    origin: Rect? = null,
    originKey: Any? = null,
    originCornerRadius: Dp = Dp.Unspecified,
    sourceHandoff: Boolean = originKey != null,
    originTint: Color = Color.Unspecified,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalLiquidSheetHost.current
    if (host == null) {
        PreviewSheetFallback(onDismissRequest, footer, content)
        return
    }
    val inspection = LocalInspectionMode.current
    val density = LocalDensity.current
    val originRadiusPx = if (originCornerRadius != Dp.Unspecified) {
        with(density) { originCornerRadius.toPx() }
    } else {
        Float.NaN
    }
    val entry = remember {
        val reclaimed = originKey?.let { host.reclaimClosingEntry(it) }
        (reclaimed ?: SheetEntry()).also {
            it.origin = origin
            it.originKey = if (origin != null && !origin.isEmpty) originKey else null
            it.sourceHandoff = sourceHandoff
            it.originTint = originTint
            it.originCornerRadiusPx = originRadiusPx
            if (inspection && !host.entries.contains(it)) host.entries.add(it)
        }
    }
    if (entry.motion?.closing != true) {
        if (origin != null && !origin.isEmpty) {
            entry.origin = origin
            entry.originKey = originKey
        }
        entry.sourceHandoff = sourceHandoff
        entry.originTint = originTint
        entry.originCornerRadiusPx = originRadiusPx
    }
    entry.content = content
    entry.footer = footer
    entry.onDismissRequest = onDismissRequest
    entry.paneTitle = paneTitle
    DisposableEffect(host, entry) {
        entry.released = false
        if (!host.entries.contains(entry)) host.entries.add(entry)
        onDispose { entry.released = true }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviewSheetFallback(
    onDismissRequest: () -> Unit,
    footer: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = NanarDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val dismiss: () -> Unit = remember(sheetState, scope, onDismissRequest) {
        { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismissRequest() } }
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = nanarSheetShape(),
        containerColor = c.sheetFallback,
        contentColor = c.textPrimary,
        scrimColor = c.scrim,
        dragHandle = { SheetDragHandle() },
    ) {
        CompositionLocalProvider(LocalLiquidSheetDismiss provides dismiss) {
            content()
            footer?.invoke()
        }
    }
}

@Composable
internal fun LiquidSheetFrame(entry: SheetEntry, host: LiquidSheetHost, solid: Boolean) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val haptics = LocalHapticFeedback.current
    val envelopeHaptics = LocalEnvelopeHaptics.current
    val inspection = LocalInspectionMode.current
    val snapMotion = shouldSnapMotion() || inspection
    val hasOrigin = entry.origin?.let { !it.isEmpty } == true
    val scope = rememberCoroutineScope()
    val motion = remember(entry) {
        SheetMotion(
            scope = scope,
            morphs = hasOrigin && !snapMotion,
            reducedMotion = snapMotion,
            designStyle = designStyle,
        ) {
            envelopeHaptics?.perform(NanarHaptic.Threshold) ?: haptics.perform(NanarHaptic.Threshold)
        }
    }
    SideEffect {
        motion.updateMotionMode(morphs = hasOrigin && !snapMotion, reducedMotion = snapMotion, designStyle = designStyle)
    }
    val gone: () -> Unit = remember(entry) { { entry.onDismissRequest() } }
    val dismiss: () -> Unit = remember(motion, gone) { { motion.close(then = gone) } }
    val scroll = remember(motion, gone) { motion.nestedScroll(gone) }
    val drag = rememberDraggableState { motion.dragBy(it) }
    val dragBoost = remember { Animatable(0f) }
    val placedAt = remember { PlacedAt() }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    DisposableEffect(entry, motion) {
        entry.motion = motion
        onDispose { }
    }
    LaunchedEffect(motion.closing) {
        if (motion.closing) {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
        }
    }
    LaunchedEffect(entry.released, motion.closed) {
        if (!entry.released) return@LaunchedEffect
        if (motion.closed) host.entries.remove(entry) else motion.close()
    }
    LaunchedEffect(motion, snapMotion, solid) {
        if (snapMotion || solid) {
            dragBoost.snapTo(0f)
            return@LaunchedEffect
        }
        var prev = motion.position
        var lastStretchStep = 0
        var decayJob: Job? = null
        snapshotFlow { motion.position }.collect { pos ->
            val delta = pos - prev
            prev = pos
            if (abs(delta) > 0.5f && motion.opened && !motion.closing) {
                val boost = (abs(delta) / 24f).coerceIn(0.25f, 1f)
                if (boost > dragBoost.value) dragBoost.snapTo(boost)
                decayJob?.cancel()
                decayJob = launch { delay(60); dragBoost.animateTo(0f, NanarSprings.calm(snapMotion)) }
            }
            if (pos < 0f && motion.height > 0f) {
                val stretch = ((-pos) / (motion.height * SheetMotion.MAX_OVERPULL)).coerceIn(0f, 1f)
                val step = (stretch * 4f).toInt().coerceIn(0, 4)
                if (step > lastStretchStep) {
                    lastStretchStep = step
                    envelopeHaptics?.playRubberBand(stretch)
                }
            } else {
                lastStretchStep = 0
            }
        }
    }
    SheetBackHandler(motion, dismiss)

    Box(Modifier.fillMaxSize()) {
        val scrimColor = if (isBlurred) Color.Black.copy(alpha = 0.56f) else c.scrim
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (inspection) 1f else motion.progress }
                .background(scrimColor)
                .then(
                    if (motion.closing) Modifier
                    else Modifier.pointerInput(dismiss) { detectTapGestures { dismiss() } },
                ),
        )
        val lowPower = LocalNanarPowerState.current.isLowPowerEffective
        val density = LocalDensity.current
        val clipCache = remember { QuantizedRoundRectClipCache() }
        val bloomBrush = remember(c.isDark) {
            val peak = if (c.isDark) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.94f)
            val mid = if (c.isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.34f)
            Brush.linearGradient(0f to peak, 0.42f to mid, 1f to peak.copy(alpha = peak.alpha * 0.58f))
        }
        val lightCoolBrush = remember {
            val ink = Color(0xFF0A1224)
            Brush.linearGradient(
                0f to ink.copy(alpha = 0.09f),
                0.42f to ink.copy(alpha = 0.06f),
                0.72f to ink.copy(alpha = 0.13f),
                1f to ink.copy(alpha = 0.19f),
            )
        }
        val topGlossColor = remember(c.isDark) {
            Color.White.copy(alpha = if (c.isDark) 0.11f else 0.44f)
        }
        val restStroke = remember(density, c.isDark) { Stroke(with(density) { (if (c.isDark) 1.5.dp else 2.2.dp).toPx() }) }
        val blurredMorphStroke = remember(density) { Stroke(with(density) { 1.dp.toPx() }) }
        val blurredRimBrush = remember(c.isDark) { blurredGlassBorderBrush(c.isDark) }
        val lightCoolStroke = remember(density) { Stroke(with(density) { 1.25.dp.toPx() }) }
        val bloomStroke = remember(density) { Stroke(with(density) { 2.dp.toPx() }) }
        val sheetRadiusDp = if (isBlurred) 24.dp else NanarRadii.Sheet
        val sheetShape = if (isBlurred) BlurredSheetShape else SheetShape
        val sheetRadiusPx = remember(density, sheetRadiusDp) { with(density) { sheetRadiusDp.toPx() } }
        val sheetOutlineCache = remember { SheetOutlineCache() }
        val sourceHandoff = entry.originKey != null && entry.sourceHandoff
        val shadowsReady = remember(motion, hasOrigin, snapMotion) {
            derivedStateOf {
                !hasOrigin || snapMotion || (!motion.morph.isRunning && abs(motion.effectiveMorph - 1f) <= 0.005f)
            }
        }
        val settleShadow = remember(entry) { Animatable(if (!hasOrigin || snapMotion) 1f else 0f) }
        LaunchedEffect(shadowsReady.value, snapMotion) {
            if (shadowsReady.value) {
                if (snapMotion) settleShadow.snapTo(1f)
                else settleShadow.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
            } else {
                settleShadow.snapTo(0f)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .springFrameRate(!snapMotion && (motion.offset.isRunning || motion.morph.isRunning || settleShadow.isRunning))
                .sheetPlacement(
                    motion = motion,
                    origin = entry.origin,
                    originCornerRadiusPx = entry.originCornerRadiusPx,
                    sourceHandoff = sourceHandoff,
                    sheetRadiusPx = sheetRadiusPx,
                    shadowsReady = { shadowsReady.value },
                    settleShadow = { settleShadow.value },
                    isDark = c.isDark,
                    lowPower = lowPower,
                    placedAt = placedAt,
                    clipCache = clipCache,
                    snapMotion = snapMotion,
                ) { sheetHeightPx = it }
                .liquid(null) {
                    material(LiquidMaterial.Sheet)
                    val ready = shadowsReady.value
                    val dragFade = if (motion.height > 0f && motion.visualOffset > 0f) {
                        (1f - (motion.visualOffset / (motion.height * 0.35f)).coerceIn(0f, 1f))
                    } else {
                        1f
                    }
                    val settledWeight = if (ready) settleShadow.value * dragFade else 0f
                    shape = if (ready) sheetShape else RectangleShape
                    val tall = if (host.sceneSize.height > 0f) (sheetHeightPx / host.sceneSize.height).coerceIn(0f, 1f) else 1f
                    val restTint = if (solid) c.sheetFallback else c.sheetTint(tall)
                    tint = if (!solid && hasOrigin && !snapMotion && entry.originTint != Color.Unspecified) {
                        val blend = (motion.effectiveMorph / 0.32f).coerceIn(0f, 1f)
                        if (blend >= 0.999f) restTint else lerp(entry.originTint, restTint, blend)
                    } else {
                        restTint
                    }
                    fallbackTint = c.sheetFallback
                    edge = if (ready) LiquidMaterial.Sheet.edge else 0f
                    shadowAlpha = settledWeight
                    rimAlpha = if (ready) settleShadow.value else 0f
                    innerShadow = ready && settledWeight > 0.005f
                    dropShadow = ready && settledWeight > 0.005f
                    cacheShadow = true
                }
                .graphicsLayer {
                    clip = shadowsReady.value
                    shape = sheetShape
                }
                .sheetSemantics(entry.paneTitle, dismiss)
                .draggable(
                    state = drag,
                    orientation = Orientation.Vertical,
                    enabled = !motion.closing,
                    onDragStopped = { velocity -> motion.release(velocity, gone) },
                )
                .nestedScroll(scroll),
        ) {
            val currentFrame = {
                if (hasOrigin && !snapMotion && placedAt.size.width > 1f) {
                    ContainerMorphMath.computeSheet(
                        morph = motion.effectiveMorph,
                        originInRoot = entry.origin,
                        sheetTopLeftInRoot = placedAt.topLeft,
                        sheetSize = placedAt.size,
                        sheetCornerRadiusPx = sheetRadiusPx,
                        originCornerRadiusPx = entry.originCornerRadiusPx,
                        closing = motion.closing,
                        sourceHandoff = sourceHandoff,
                        isAnimating = motion.morph.isRunning,
                    )
                } else {
                    ContainerMorphMath.settled(placedAt.size, sheetRadiusPx)
                }
            }
            SheetBody(
                dismiss = dismiss,
                interactive = !motion.closing,
                footer = entry.footer,
                frameProvider = currentFrame,
                content = entry.content,
            )
            if (!snapMotion && !lowPower && !inspection) {
                Box(
                    Modifier
                        .matchParentSize()
                        .drawBehind {
                            val frame = currentFrame()
                            val morphing = !frame.isSettled || !shadowsReady.value
                            if (isBlurred) {
                                if (morphing && frame.surfaceAlpha > 0.01f) {
                                    drawRoundRect(
                                        brush = blurredRimBrush,
                                        topLeft = frame.clipRect.topLeft,
                                        size = frame.clipRect.size,
                                        cornerRadius = CornerRadius(frame.cornerRadiusPx),
                                        alpha = frame.surfaceAlpha,
                                        style = blurredMorphStroke,
                                    )
                                }
                                return@drawBehind
                            }
                            val bloom = (frame.edgeBloom + dragBoost.value * 0.85f).coerceIn(0f, 1f)
                            val rimWeight = if (morphing) frame.surfaceAlpha else (1f - settleShadow.value)
                            if (rimWeight > 0.01f) {
                                val topLeft = if (morphing) frame.clipRect.topLeft else Offset.Zero
                                val rectSize = if (morphing) frame.clipRect.size else size
                                val glossH = minOf(rectSize.height, 6.5.dp.toPx())
                                val glossAlpha = rimWeight * motion.effectiveMorph.coerceIn(0f, 1f)
                                if (glossH > 1f && glossAlpha > 0.01f) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(topGlossColor.copy(alpha = topGlossColor.alpha * glossAlpha), Color.Transparent),
                                            startY = topLeft.y,
                                            endY = topLeft.y + glossH,
                                        ),
                                        topLeft = topLeft,
                                        size = Size(rectSize.width, glossH),
                                    )
                                }
                                if (morphing) {
                                    val cr = CornerRadius(frame.cornerRadiusPx)
                                    drawRoundRect(
                                        brush = bloomBrush,
                                        topLeft = topLeft,
                                        size = rectSize,
                                        cornerRadius = cr,
                                        alpha = rimWeight * if (c.isDark) 0.40f else 0.78f,
                                        style = restStroke,
                                    )
                                    if (!c.isDark) {
                                        drawRoundRect(
                                            brush = lightCoolBrush,
                                            topLeft = topLeft,
                                            size = rectSize,
                                            cornerRadius = cr,
                                            alpha = rimWeight,
                                            style = lightCoolStroke,
                                        )
                                    }
                                } else {
                                    val outline = sheetOutlineCache.forSize(size, sheetShape, layoutDirection, this)
                                    drawOutline(
                                        outline = outline,
                                        brush = bloomBrush,
                                        alpha = rimWeight * if (c.isDark) 0.40f else 0.78f,
                                        style = restStroke,
                                    )
                                    if (!c.isDark) {
                                        drawOutline(
                                            outline = outline,
                                            brush = lightCoolBrush,
                                            alpha = rimWeight,
                                            style = lightCoolStroke,
                                        )
                                    }
                                }
                            }
                            if (bloom > 0.01f) {
                                if (morphing) {
                                    drawRoundRect(
                                        brush = bloomBrush,
                                        topLeft = frame.clipRect.topLeft,
                                        size = frame.clipRect.size,
                                        cornerRadius = CornerRadius(frame.cornerRadiusPx),
                                        alpha = bloom * if (c.isDark) 0.50f else 0.62f,
                                        style = bloomStroke,
                                    )
                                } else {
                                    val outline = sheetOutlineCache.forSize(size, sheetShape, layoutDirection, this)
                                    drawOutline(
                                        outline = outline,
                                        brush = bloomBrush,
                                        alpha = bloom * if (c.isDark) 0.50f else 0.62f,
                                        style = bloomStroke,
                                    )
                                }
                            }
                        },
                )
            }
        }
    }
}

@Composable
private fun SheetBody(
    dismiss: () -> Unit,
    interactive: Boolean,
    footer: (@Composable () -> Unit)?,
    frameProvider: () -> nl.nanartravel.app.ui.motion.ContainerMorphFrame,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = NanarDesign.colors
    val density = LocalDensity.current
    var footerPx by remember { mutableIntStateOf(0) }
    val footerHeight = if (footerPx > 0) with(density) { footerPx.toDp() } else DefaultFooterHeight
    val insets = SheetInsets(
        top = SheetHandleHeight,
        bottom = if (footer == null) FooterGap else footerHeight + 4.dp,
    )
    val topScrim = remember(c.sheetFallback) {
        Brush.verticalGradient(
            0f to c.sheetFallback.copy(alpha = 0.88f),
            0.55f to c.sheetFallback.copy(alpha = 0.42f),
            1f to Color.Transparent,
        )
    }
    val bottomScrim = remember(c.sheetFallback) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.28f to c.sheetFallback.copy(alpha = 0.80f),
            1f to c.sheetFallback.copy(alpha = 0.96f),
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val frame = frameProvider()
                alpha = frame.contentAlpha
                scaleX = frame.contentScale
                scaleY = frame.contentScale
                transformOrigin = TransformOrigin(frame.pivotX, frame.pivotY)
            },
    ) {
        CompositionLocalProvider(
            LocalLiquidSheetDismiss provides dismiss,
            LocalSheetInsets provides insets,
            LocalLiquidInteractive provides interactive,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(SheetHandleHeight + TopEdgeDepth)
                    .background(topScrim),
            )
            Box(Modifier.align(Alignment.TopCenter)) { SheetDragHandle() }
            if (footer != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { footerPx = it.height }
                        .background(bottomScrim)
                        .padding(top = FooterFade),
                ) {
                    CompositionLocalProvider(LocalSheetLiquid provides null) { footer() }
                }
            }
        }
    }
}

@Composable
private fun SheetDragHandle() {
    Box(
        modifier = Modifier.fillMaxWidth().height(SheetHandleHeight),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 36.dp, height = 4.dp)
                .background(NanarDesign.colors.textTertiary.copy(alpha = 0.45f), Capsule),
        )
    }
}

@Composable
private fun Modifier.sheetPlacement(
    motion: SheetMotion,
    origin: Rect?,
    originCornerRadiusPx: Float,
    sourceHandoff: Boolean,
    sheetRadiusPx: Float,
    shadowsReady: () -> Boolean,
    settleShadow: () -> Float,
    isDark: Boolean,
    lowPower: Boolean,
    placedAt: PlacedAt,
    clipCache: QuantizedRoundRectClipCache,
    snapMotion: Boolean,
    onHeightMeasured: (Float) -> Unit,
): Modifier {
    val density = LocalDensity.current
    val inspection = LocalInspectionMode.current
    val navInsets = WindowInsets.navigationBars
    val imeInsets = WindowInsets.ime
    val lockedBottomPx = remember { intArrayOf(-1) }
    val below = navInsets.getBottom(density) + with(density) { SheetMargin.toPx() }
    val frameFor: (Size) -> nl.nanartravel.app.ui.motion.ContainerMorphFrame = { sz ->
        val anchor = origin?.takeIf { !it.isEmpty }
        if (anchor != null && !snapMotion && sz.width > 1f) {
            ContainerMorphMath.computeSheet(
                morph = motion.effectiveMorph,
                originInRoot = anchor,
                sheetTopLeftInRoot = placedAt.topLeft,
                sheetSize = sz,
                sheetCornerRadiusPx = sheetRadiusPx,
                originCornerRadiusPx = originCornerRadiusPx,
                closing = motion.closing,
                sourceHandoff = sourceHandoff,
                isAnimating = motion.morph.isRunning,
            )
        } else {
            ContainerMorphMath.settled(sz, sheetRadiusPx)
        }
    }
    return this
        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
        .padding(top = SheetTopGap)
        .layout { measurable, constraints ->
            val liveBottom = maxOf(navInsets.getBottom(this), imeInsets.getBottom(this))
            val bottomPad = if (motion.closing && lockedBottomPx[0] >= 0) {
                lockedBottomPx[0]
            } else {
                liveBottom.also { lockedBottomPx[0] = it }
            }
            val maxH = (constraints.maxHeight - bottomPad).coerceAtLeast(0)
            val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = maxH))
            layout(placeable.width, placeable.height + bottomPad) {
                placeable.placeRelative(0, 0)
            }
        }
        .padding(start = SheetMargin, end = SheetMargin, bottom = SheetMargin)
        .onSizeChanged {
            placedAt.size = Size(it.width.toFloat(), it.height.toFloat())
            onHeightMeasured(it.height.toFloat())
            motion.measured(it.height + below)
        }
        .onPlaced { placedAt.topLeft = it.positionInRoot() }
        .offset { IntOffset(0, if (inspection) 0 else motion.visualOffset.roundToInt()) }
        .graphicsLayer {
            if (inspection) { alpha = 1f; return@graphicsLayer }
            if (!motion.opened) { alpha = 0f; return@graphicsLayer }
            val hasOrigin = origin?.let { !it.isEmpty } == true
            val visualY = motion.visualOffset
            val dragFrac = if (motion.height > 0f && visualY > 0f) (visualY / motion.height).coerceIn(0f, 1f) else 0f
            val dragScale = if (!snapMotion) 1f - 0.04f * dragFrac else 1f
            if (hasOrigin && !snapMotion) {
                val frame = frameFor(size)
                alpha = frame.surfaceAlpha
                scaleX = frame.scaleX * dragScale
                scaleY = frame.scaleY * dragScale
                translationX = frame.translationX
                translationY = frame.translationY
                transformOrigin = if (frame.isSettled) TransformOrigin.Center else TransformOrigin(frame.pivotX, frame.pivotY)
            } else {
                val back = motion.back
                val backScale = (1f - 0.06f * back) * dragScale
                alpha = 1f
                scaleX = backScale
                scaleY = backScale
                translationX = 0f
                translationY = back * 16.dp.toPx()
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            clip = false
        }
        .then(
            if (!isDark && !lowPower && !snapMotion && !inspection) {
                Modifier.drawBehind {
                    if (!motion.opened || origin == null || origin.isEmpty) return@drawBehind
                    val settledAlpha = if (shadowsReady()) settleShadow() else 0f
                    val visualY = motion.visualOffset
                    val dragFade = if (motion.height > 0f && visualY > 0f) {
                        (1f - (visualY / (motion.height * 0.35f)).coerceIn(0f, 1f))
                    } else {
                        1f
                    }
                    val elev = (motion.effectiveMorph.coerceIn(0f, 1f) * dragFade * (1f - settledAlpha)).coerceIn(0f, 1f)
                    if (elev <= 0.005f) return@drawBehind
                    val frame = frameFor(size)
                    drawLightMorphShadow(frame.clipRect, frame.cornerRadiusPx, elev)
                }
            } else {
                Modifier
            },
        )
        .graphicsLayer {
            if (inspection || !motion.opened || snapMotion || origin == null || origin.isEmpty) {
                clip = false
                return@graphicsLayer
            }
            val frame = frameFor(size)
            if (!frame.isSettled || !shadowsReady()) {
                clip = true
                shape = clipCache.forRect(frame.clipRect, frame.cornerRadiusPx)
            } else {
                clip = false
            }
        }
}

private val LightMorphShadowColor = Color(0xFF0A1224)

internal fun DrawScope.drawLightMorphShadow(rect: Rect, cornerRadiusPx: Float, elevation: Float) {
    drawMorphShadowLayer(rect, cornerRadiusPx, spreadPx = 16.dp.toPx(), offsetYPx = 6.5.dp.toPx(), alpha = 0.008f * elevation)
    drawMorphShadowLayer(rect, cornerRadiusPx, spreadPx = 12.dp.toPx(), offsetYPx = 5.5.dp.toPx(), alpha = 0.013f * elevation)
    drawMorphShadowLayer(rect, cornerRadiusPx, spreadPx = 8.dp.toPx(), offsetYPx = 4.2.dp.toPx(), alpha = 0.019f * elevation)
    drawMorphShadowLayer(rect, cornerRadiusPx, spreadPx = 4.5.dp.toPx(), offsetYPx = 2.8.dp.toPx(), alpha = 0.026f * elevation)
    drawMorphShadowLayer(rect, cornerRadiusPx, spreadPx = 2.dp.toPx(), offsetYPx = 1.8.dp.toPx(), alpha = 0.032f * elevation)
    drawMorphShadowLayer(rect, cornerRadiusPx, spreadPx = 0.5.dp.toPx(), offsetYPx = 1.dp.toPx(), alpha = 0.038f * elevation)
}

private fun DrawScope.drawMorphShadowLayer(
    rect: Rect,
    cornerRadiusPx: Float,
    spreadPx: Float,
    offsetYPx: Float,
    alpha: Float,
) {
    drawRoundRect(
        color = LightMorphShadowColor,
        topLeft = Offset(rect.left - spreadPx, rect.top - spreadPx + offsetYPx),
        size = Size(rect.width + spreadPx * 2f, rect.height + spreadPx * 2f),
        cornerRadius = CornerRadius(cornerRadiusPx + spreadPx * 0.70f),
        alpha = alpha,
    )
}

@Composable
internal fun Modifier.sheetSemantics(title: String?, dismiss: () -> Unit): Modifier {
    val closeLabel = currentLiquidStrings.sheetClose
    return semantics {
        isTraversalGroup = true
        if (title != null) paneTitle = title
        dismiss(label = closeLabel) {
            dismiss()
            true
        }
    }
}

@Composable
internal fun SheetBackHandler(motion: SheetMotion, dismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snap = shouldSnapMotion()
    val designStyle = NanarDesign.designStyle
    PredictiveBackHandler(enabled = !motion.closing) { events ->
        try {
            events.collect { motion.back = it.progress }
            dismiss()
        } catch (e: CancellationException) {
            scope.launch {
                if (snap) {
                    motion.back = 0f
                } else {
                    animate(motion.back, 0f, animationSpec = NanarSprings.fluidMorph(designStyle)) { v, _ -> motion.back = v }
                }
            }
            throw e
        }
    }
}

private class PlacedAt {
    var topLeft: Offset = Offset.Zero
    var size: androidx.compose.ui.geometry.Size = androidx.compose.ui.geometry.Size.Zero
}

private class SheetOutlineCache {
    private var cachedSize: Size = Size.Unspecified
    private var cachedShape: androidx.compose.ui.graphics.Shape? = null
    private var cachedDir: LayoutDirection? = null
    private var cachedDensity: Float = Float.NaN
    private var cached: Outline? = null

    fun forSize(
        size: Size,
        shape: androidx.compose.ui.graphics.Shape,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val existing = cached
        if (existing != null && cachedSize == size && cachedShape == shape &&
            cachedDir == layoutDirection && cachedDensity == density.density
        ) {
            return existing
        }
        return shape.createOutline(size, layoutDirection, density).also {
            cachedSize = size
            cachedShape = shape
            cachedDir = layoutDirection
            cachedDensity = density.density
            cached = it
        }
    }
}
