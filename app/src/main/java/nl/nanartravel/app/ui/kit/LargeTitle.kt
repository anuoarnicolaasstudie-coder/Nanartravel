package nl.nanartravel.app.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.design.LivingCanvasFields
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.design.livingCanvas
import nl.nanartravel.app.ui.design.resolveCanvasFields
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.LocalLiquidLight
import nl.nanartravel.app.ui.liquid.liquefiable
import nl.nanartravel.app.ui.motion.LocalAllowPourIn

val LiquidScreenMargin = 16.dp
private val TopBarHeight = 56.dp
private val PinnedBarHeight = 52.dp
private val DockGap = 12.dp
private val MinHeightForOpenDock = 600.dp

/** Reports the current dock height in pixels so root overlays ([LiquidBanner]) clear it cleanly. */
val LocalDockHeightSink = staticCompositionLocalOf<MutableIntState?> { null }

/** Active tab's single shared [LiquidState]. Content is [liquefiable]; dock, nav bar, banner are siblings. */
val LocalTabLiquid = staticCompositionLocalOf<LiquidState?> { null }

/** Collapsing One UI title bar that crossfades from [title] to [compactTitle] as [scrollFraction] rises. */
@Composable
fun LargeTitle(
    title: String,
    compactTitle: String = title,
    scrollFraction: () -> Float = { 0f },
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = NanarDesign.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(TopBarHeight)
            .padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .semantics { heading() }
                    .graphicsLayer { alpha = (1f - (scrollFraction() - 0.5f) / 0.25f).coerceIn(0f, 1f) },
            )
            Text(
                text = compactTitle,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clearAndSetSemantics {}
                    .graphicsLayer { alpha = ((scrollFraction() - 0.7f) / 0.25f).coerceIn(0f, 1f) },
            )
        }
        actions()
    }
}

/**
 * One UI viewing/interaction screen layout for Liquid One UI:
 * - wraps the [LivingCanvas] + scrollable list in a single sibling [Modifier.liquefiable] ([tabLiquid]);
 * - wires [LocalLiquidLight] scroll lean to the list offset;
 * - collapses [bottomDock] to a compact pill on scroll and reports dock height via [LocalDockHeightSink];
 * - renders [bottomDock] outside the `liquefiable` source so it samples the tab layer cleanly.
 */
@Composable
fun LiquidViewingLayout(
    title: String,
    compactTitle: String = title,
    viewingContent: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    pinnedBar: (@Composable () -> Unit)? = null,
    titleActions: @Composable RowScope.() -> Unit = {},
    itemSpacing: Dp = 12.dp,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    viewingFraction: Float = 0.35f,
    minViewingHeight: Dp = 170.dp,
    canvasFields: LivingCanvasFields = resolveCanvasFields(NanarDesign.colors),
    tabLiquid: LiquidState? = LocalTabLiquid.current,
    listState: LazyListState = rememberLazyListState(),
    bottomDock: (@Composable (collapsed: Boolean, expand: () -> Unit) -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val safeArea = WindowInsets.safeDrawing.exclude(WindowInsets.ime).asPaddingValues()
    val bottomClearance = liquidNavBarClearance()
    val dockHeightSink = LocalDockHeightSink.current
    val liquidLight = LocalLiquidLight.current

    DisposableEffect(listState, liquidLight) {
        val source = { listState.firstVisibleItemIndex * 300f + listState.firstVisibleItemScrollOffset }
        liquidLight.scrollSource = source
        onDispose { if (liquidLight.scrollSource === source) liquidLight.scrollSource = { 0f } }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val topBarBottom = safeArea.calculateTopPadding() + TopBarHeight
        val pinnedHeight = if (pinnedBar != null) PinnedBarHeight else 0.dp
        val viewingHeight = (maxHeight * viewingFraction).coerceIn(topBarBottom + minViewingHeight, topBarBottom + 300.dp)
        val density = LocalDensity.current
        var dockPx by remember { mutableIntStateOf(0) }
        val dockClearance = if (bottomDock != null) with(density) { dockPx.toDp() } + DockGap else 0.dp
        val hysteresisPx = with(density) { 28.dp.toPx() }
        val dockCompactState = rememberSaveable { mutableStateOf(false) }

        val dockScrollConnection = remember(listState, hysteresisPx) {
            object : NestedScrollConnection {
                var accum = 0f
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    val dy = available.y
                    if (dy < 0f && !dockCompactState.value) {
                        accum = (accum - dy).coerceAtLeast(0f)
                        val pastTop = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 40
                        if (pastTop && accum >= hysteresisPx) { dockCompactState.value = true; accum = 0f }
                    } else if (dy > 0f && dockCompactState.value) {
                        accum = (accum + dy).coerceAtLeast(0f)
                        if (accum >= hysteresisPx) { dockCompactState.value = false; accum = 0f }
                    } else if (dy != 0f) {
                        accum = 0f
                    }
                    return Offset.Zero
                }
            }
        }
        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 20 }
                .collect { atTop -> if (atTop) { dockCompactState.value = false; dockScrollConnection.accum = 0f } }
        }
        val allowPourIn = remember(listState) {
            { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40 }
        }

        val scope = rememberCoroutineScope()
        val tooLow = maxHeight < MinHeightForOpenDock
        var viewingItemPx by remember { mutableIntStateOf(0) }
        val viewingScrollPx = remember(listState) {
            { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE }
        }

        val listBox: @Composable () -> Unit = {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = safeArea.calculateStartPadding(layoutDirection) + LiquidScreenMargin,
                    end = safeArea.calculateEndPadding(layoutDirection) + LiquidScreenMargin,
                    top = topBarBottom,
                    bottom = bottomClearance + dockClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(itemSpacing),
            ) {
                item(key = "viewing_area", contentType = "viewing_area") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = viewingHeight - topBarBottom + pinnedHeight)
                            .onSizeChanged { viewingItemPx = it.height }
                            .graphicsLayer {
                                val scrolled = viewingScrollPx().coerceAtMost(size.height)
                                translationY = scrolled * 0.35f
                                alpha = (1f - scrolled / (size.height * 0.7f)).coerceIn(0f, 1f)
                            }
                            .padding(bottom = pinnedHeight),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        content = viewingContent,
                    )
                }
                content()
            }
        }

        val sourceMod = if (tabLiquid != null) Modifier.liquefiable(tabLiquid) else Modifier
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(dockScrollConnection)
                .then(sourceMod)
                .livingCanvas(canvasFields),
        ) {
            CompositionLocalProvider(LocalAllowPourIn provides allowPourIn) {
                if (onRefresh != null) {
                    LiquidPullToRefresh(
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) { listBox() }
                } else {
                    listBox()
                }
            }
        }

        val scrollTick = remember(listState) {
            {
                listState.firstVisibleItemIndex * 100_000 +
                    listState.firstVisibleItemScrollOffset +
                    listState.layoutInfo.totalItemsCount
            }
        }
        LiquidEdgeBlur(
            tabLiquid = tabLiquid,
            fromTop = true,
            blurRadius = 14.dp,
            veilAlpha = 0.46f,
            scrollTick = scrollTick,
            modifier = Modifier
                .fillMaxWidth()
                .height(topBarBottom + 10.dp),
            alphaProvider = { (viewingScrollPx() / max(viewingItemPx * 0.45f, 1f)).coerceIn(0f, 1f) },
        )

        if (pinnedBar != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PinnedBarHeight)
                    .offset {
                        val stuckY = topBarBottom.roundToPx()
                        val restingY = stuckY + viewingItemPx - PinnedBarHeight.roundToPx()
                        val scrolled = viewingScrollPx().coerceAtMost(restingY.toFloat()).toInt()
                        IntOffset(0, max(stuckY, restingY - scrolled))
                    },
                contentAlignment = Alignment.CenterStart,
            ) { pinnedBar() }
        }

        LiquidEdgeBlur(
            tabLiquid = tabLiquid,
            fromTop = false,
            blurRadius = 10.dp,
            veilAlpha = 0.14f,
            scrollTick = scrollTick,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(safeArea.calculateBottomPadding() + 28.dp),
        )

        if (bottomDock != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = safeArea.calculateStartPadding(layoutDirection) + LiquidScreenMargin,
                        end = safeArea.calculateEndPadding(layoutDirection) + LiquidScreenMargin,
                        bottom = bottomClearance - DockGap,
                    )
                    .onSizeChanged {
                        dockPx = max(dockPx, it.height)
                        dockHeightSink?.intValue = it.height
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                DockSlot(
                    dockCompactState = dockCompactState,
                    tooLow = tooLow,
                    onExpand = {
                        dockCompactState.value = false
                        dockScrollConnection.accum = 0f
                        scope.launch { listState.animateScrollToItem(0) }
                    },
                    bottomDock = bottomDock,
                )
            }
        }

        LargeTitle(
            title = title,
            compactTitle = compactTitle,
            scrollFraction = { viewingScrollPx() / max(viewingItemPx, 1) },
            modifier = Modifier.padding(top = safeArea.calculateTopPadding()),
            actions = titleActions,
        )
    }
}

@Composable
private fun DockSlot(
    dockCompactState: State<Boolean>,
    tooLow: Boolean,
    onExpand: () -> Unit,
    bottomDock: @Composable (collapsed: Boolean, expand: () -> Unit) -> Unit,
) {
    bottomDock(dockCompactState.value || tooLow, onExpand)
}


private class EdgeCoordsRef {
    var coords: LayoutCoordinates? = null
}

@Composable
fun LiquidEdgeBlur(
    tabLiquid: LiquidState?,
    fromTop: Boolean,
    blurRadius: Dp,
    veilAlpha: Float,
    scrollTick: () -> Int,
    modifier: Modifier = Modifier,
    alphaProvider: () -> Float = { 1f },
) {
    val colors = NanarDesign.colors
    val isBlurred = NanarDesign.designStyle.isBlurredGlass
    if (isBlurred) {
        if (!fromTop) return
        val topScrim = remember(colors.canvas) {
            Brush.verticalGradient(
                0f to colors.canvas.copy(alpha = 0.85f),
                0.70f to colors.canvas.copy(alpha = 0.40f),
                1f to Color.Transparent,
            )
        }
        Box(
            modifier = modifier.drawWithContent {
                val a = alphaProvider().coerceIn(0f, 1f)
                if (a > 0.005f) drawRect(topScrim, alpha = a)
            },
        )
        return
    }
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective || LocalInspectionMode.current
    val blurLayer = if (!lowPower) rememberGraphicsLayer() else null
    val compositeLayer = if (!lowPower) rememberGraphicsLayer() else null
    val selfCoordsRef = remember { EdgeCoordsRef() }
    val density = LocalDensity.current
    val scale = 0.25f
    val blurEffect = remember(lowPower, blurRadius, density) {
        if (lowPower) null
        else {
            val radiusPx = with(density) { (blurRadius.toPx() * scale).coerceAtLeast(0.5f) }
            BlurEffect(radiusPx, radiusPx, TileMode.Clamp)
        }
    }
    val veil = remember(lowPower, fromTop, colors.canvas, veilAlpha) {
        if (lowPower) null
        else if (fromTop) {
            Brush.verticalGradient(0f to colors.canvas.copy(alpha = veilAlpha), 0.72f to colors.canvas.copy(alpha = veilAlpha * 0.5f), 1f to Color.Transparent)
        } else {
            Brush.verticalGradient(0f to Color.Transparent, 0.40f to colors.canvas.copy(alpha = veilAlpha * 0.4f), 1f to colors.canvas.copy(alpha = veilAlpha))
        }
    }
    val mask = remember(lowPower, fromTop) {
        if (lowPower) null
        else if (fromTop) {
            Brush.verticalGradient(0f to Color.Black, 0.74f to Color.Black, 1f to Color.Transparent)
        } else {
            Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color.Black.copy(alpha = 0.75f), 1f to Color.Black)
        }
    }
    val fallback = remember(fromTop, colors.canvas) {
        if (fromTop) {
            Brush.verticalGradient(0f to colors.canvas.copy(alpha = 0.94f), 0.74f to colors.canvas.copy(alpha = 0.76f), 1f to Color.Transparent)
        } else {
            Brush.verticalGradient(0f to Color.Transparent, 0.45f to colors.canvas.copy(alpha = 0.32f), 1f to colors.canvas.copy(alpha = 0.62f))
        }
    }

    Box(
        modifier = modifier
            .onPlaced { selfCoordsRef.coords = it }
            .drawWithContent {
                val a = alphaProvider().coerceIn(0f, 1f)
                if (a <= 0.005f) return@drawWithContent
                scrollTick()
                val srcLayer = tabLiquid?.layer
                val srcCoords = tabLiquid?.sourceCoordinates?.takeIf { it.isAttached }
                val sc = selfCoordsRef.coords?.takeIf { it.isAttached }
                val bLayer = blurLayer
                val cLayer = compositeLayer
                val bEffect = blurEffect
                val veilBrush = veil
                val maskBrush = mask
                if (!lowPower && bLayer != null && cLayer != null && bEffect != null &&
                    veilBrush != null && maskBrush != null &&
                    srcLayer != null && srcCoords != null && sc != null &&
                    srcCoords.size.width > 0 && srcCoords.size.height > 0 &&
                    size.width >= 1f && size.height >= 1f
                ) {
                    val origin = sc.localPositionOf(srcCoords, Offset.Zero)
                    val bw = max(1, ceil(size.width * scale).toInt())
                    val bh = max(1, ceil(size.height * scale).toInt())
                    if (bLayer.renderEffect !== bEffect) bLayer.renderEffect = bEffect
                    bLayer.record(IntSize(bw, bh)) {
                        scale(scale, scale, Offset.Zero) { translate(origin.x, origin.y) { drawLayer(srcLayer) } }
                    }
                    cLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                    cLayer.alpha = a
                    cLayer.record(IntSize(bw, bh)) {
                        drawLayer(bLayer)
                        drawRect(veilBrush)
                        drawRect(maskBrush, blendMode = BlendMode.DstIn)
                    }
                    scale(1f / scale, 1f / scale, Offset.Zero) { drawLayer(cLayer) }
                } else {
                    drawRect(fallback, alpha = a)
                }
            },
    )
}
