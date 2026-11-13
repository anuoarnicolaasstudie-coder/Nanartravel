package nl.nanartravel.app.ui.kit

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarRadii
import nl.nanartravel.app.ui.design.SheetShape
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.liquefiable
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.liquid.rememberLiquidState
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.SheetMotion
import nl.nanartravel.app.ui.motion.nestedScroll
import nl.nanartravel.app.ui.motion.perform

internal val SheetMargin = 8.dp
internal val SheetHandleHeight = 24.dp
private val SheetTopGap = 24.dp
private val TopEdgeDepth = 20.dp
private val FooterFade = 18.dp
private val FooterGap = 12.dp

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
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalLiquidSheetHost.current
    if (host == null) {
        PreviewSheetFallback(onDismissRequest, footer, content)
        return
    }
    val inspection = LocalInspectionMode.current
    val entry = remember {
        SheetEntry().also {
            it.origin = origin
            if (inspection) host.entries.add(it)
        }
    }
    entry.content = content
    entry.footer = footer
    entry.onDismissRequest = onDismissRequest
    entry.paneTitle = paneTitle
    DisposableEffect(host, entry) {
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
        shape = SheetShape,
        containerColor = c.sheetTintFull.copy(alpha = 0.98f),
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
    val haptics = LocalHapticFeedback.current
    val envelopeHaptics = LocalEnvelopeHaptics.current
    val inspection = LocalInspectionMode.current
    val reducedMotion = NanarDesign.reducedMotion || inspection
    val scope = rememberCoroutineScope()
    val motion = remember(reducedMotion) {
        SheetMotion(scope, morphs = entry.origin != null, reducedMotion = reducedMotion) {
            envelopeHaptics?.perform(NanarHaptic.Threshold) ?: haptics.perform(NanarHaptic.Threshold)
        }
    }
    val gone: () -> Unit = remember(entry) { { entry.onDismissRequest() } }
    val dismiss: () -> Unit = remember(motion, gone) { { motion.close(then = gone) } }
    val scroll = remember(motion, gone) { motion.nestedScroll(gone) }
    val drag = rememberDraggableState { motion.dragBy(it) }
    val dragBoost = remember { Animatable(0f) }
    val placedAt = remember { PlacedAt() }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }

    DisposableEffect(entry, motion) {
        entry.motion = motion
        onDispose { }
    }
    LaunchedEffect(entry.released, motion.closed) {
        if (!entry.released) return@LaunchedEffect
        if (motion.closed) host.entries.remove(entry) else motion.close()
    }
    LaunchedEffect(motion) {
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
                decayJob = launch { delay(60); dragBoost.animateTo(0f, NanarSprings.calm()) }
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
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (inspection) 1f else motion.progress }
                .background(c.scrim)
                .then(
                    if (motion.closing) Modifier
                    else Modifier.pointerInput(dismiss) { detectTapGestures { dismiss() } },
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .sheetPlacement(motion, entry.origin, placedAt) { sheetHeightPx = it }
                .sheetMorphClip(motion, entry.origin, placedAt)
                .liquid(if (solid) null else host.activeTabLiquid) {
                    material(LiquidMaterial.Sheet)
                    shape = SheetShape
                    val tall = if (host.sceneSize.height > 0f) (sheetHeightPx / host.sceneSize.height).coerceIn(0f, 1f) else 1f
                    tint = c.sheetTint(tall)
                    fallbackTint = c.sheetTintFull.copy(alpha = if (c.isDark) 0.96f else 0.98f)
                    edge = LiquidMaterial.Sheet.edge + 0.16f * dragBoost.value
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
            SheetBody(
                motion = motion,
                dismiss = dismiss,
                entrance = if (entry.origin == null) Modifier.sheetMorphEntrance() else Modifier,
                footer = entry.footer,
                content = entry.content,
            )
        }
    }
}

private val TopMask = Brush.verticalGradient(
    0f to Color.Black,
    0.55f to Color.Black.copy(alpha = 0.85f),
    1f to Color.Transparent,
)
private val BottomMask = Brush.verticalGradient(
    0f to Color.Transparent,
    0.24f to Color.Black,
)

@Composable
private fun ColumnScope.SheetBody(
    motion: SheetMotion,
    dismiss: () -> Unit,
    entrance: Modifier,
    footer: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = NanarDesign.colors
    val sheetContentLiquid = rememberLiquidState()
    val density = LocalDensity.current
    var footerPx by remember { mutableIntStateOf(0) }
    val footerHeight by animateDpAsState(
        targetValue = with(density) { footerPx.toDp() },
        animationSpec = NanarSprings.fluidMorph(NanarDesign.reducedMotion),
        label = "sheetFooterHeight",
    )
    val insets = SheetInsets(
        top = SheetHandleHeight,
        bottom = if (footer == null) FooterGap else footerHeight + 4.dp,
    )
    Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
        CompositionLocalProvider(LocalLiquidSheetDismiss provides dismiss, LocalSheetInsets provides insets) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .morphContent(motion)
                    .then(entrance)
                    .liquefiable(sheetContentLiquid),
                content = content,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(SheetHandleHeight + TopEdgeDepth)
                    .morphContent(motion)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(brush = TopMask, blendMode = BlendMode.DstIn)
                    }
                    .liquid(sheetContentLiquid) {
                        material(LiquidMaterial.Dock)
                        shape = RectangleShape
                        tint = c.sheetTint(0.5f).copy(alpha = 0.55f)
                        fallbackTint = c.sheetTintFull.copy(alpha = 0.92f)
                        edge = 0f
                    },
            )
            Box(Modifier.align(Alignment.TopCenter).morphContent(motion)) { SheetDragHandle() }
            if (footer != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { footerPx = it.height }
                        .morphContent(motion)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(brush = BottomMask, blendMode = BlendMode.DstIn)
                        }
                        .liquid(sheetContentLiquid) {
                            material(LiquidMaterial.Dock)
                            shape = RectangleShape
                            tint = c.dockTint
                            fallbackTint = c.sheetTintFull.copy(alpha = 0.96f)
                            edge = 0f
                        }
                        .padding(top = FooterFade),
                ) {
                    CompositionLocalProvider(LocalSheetLiquid provides sheetContentLiquid) { footer() }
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
    placedAt: PlacedAt,
    onHeightMeasured: (Float) -> Unit,
): Modifier {
    val density = LocalDensity.current
    val inspection = LocalInspectionMode.current
    val below = WindowInsets.navigationBars.getBottom(density) + with(density) { SheetMargin.toPx() }
    return this
        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
        .padding(top = SheetTopGap)
        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom))
        .padding(start = SheetMargin, end = SheetMargin, bottom = SheetMargin)
        .onSizeChanged {
            onHeightMeasured(it.height.toFloat())
            motion.measured(it.height + below)
        }
        .onPlaced { placedAt.topLeft = it.positionInRoot() }
        .offset { IntOffset(0, if (inspection) 0 else motion.offset.value.roundToInt()) }
        .graphicsLayer {
            alpha = if (motion.opened || inspection) 1f else 0f
            val back = motion.back
            if (origin != null && size.width > 0f && size.height > 0f) {
                val center = origin.center - placedAt.topLeft
                val scale = 1f - 0.10f * back
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(
                    (center.x / size.width).coerceIn(0f, 1f),
                    (center.y / size.height).coerceIn(0f, 1f),
                )
            } else {
                val scale = 1f - 0.06f * back
                scaleX = scale
                scaleY = scale
                translationY = back * 16.dp.toPx()
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
        }
}

private fun Modifier.sheetMorphClip(
    motion: SheetMotion,
    origin: Rect?,
    placedAt: PlacedAt,
): Modifier {
    if (origin == null) return this
    return graphicsLayer {
        val m = motion.morph.value
        clip = true
        shape = if (m >= 1f) {
            SheetShape
        } else {
            val from = origin.translate(-placedAt.topLeft)
            val corner = NanarRadii.Sheet.toPx()
            val start = minOf(corner, from.height / 2f)
            MorphShape(lerp(from, Rect(Offset.Zero, size), m), lerp(start, corner, m))
        }
    }
}

private fun Modifier.morphContent(motion: SheetMotion): Modifier = graphicsLayer {
    alpha = ((motion.morph.value - 0.45f) / 0.55f).coerceIn(0f, 1f)
}

@Composable
private fun Modifier.sheetMorphEntrance(): Modifier {
    if (LocalInspectionMode.current || NanarDesign.reducedMotion) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, NanarSprings.bouncy()) }
    return graphicsLayer {
        val p = progress.value
        val s = 0.93f + 0.07f * p
        scaleX = s
        scaleY = s
        alpha = p.coerceIn(0f, 1f)
        transformOrigin = TransformOrigin(0.5f, 0.85f)
    }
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
    val reducedMotion = NanarDesign.reducedMotion
    PredictiveBackHandler(enabled = !motion.closing) { events ->
        try {
            events.collect { motion.back = it.progress }
            dismiss()
        } catch (e: CancellationException) {
            scope.launch {
                if (reducedMotion) {
                    motion.back = 0f
                } else {
                    animate(motion.back, 0f, animationSpec = NanarSprings.snappyMicro()) { v, _ -> motion.back = v }
                }
            }
            throw e
        }
    }
}

private class PlacedAt {
    var topLeft: Offset = Offset.Zero
}

private class MorphShape(private val rect: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(rect, CornerRadius(radius)))
}
