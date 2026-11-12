package nl.nanartravel.app.ui.components

import androidx.compose.runtime.DisposableEffect
import nl.nanartravel.app.ui.glass.LocalGlassLight
import nl.nanartravel.app.ui.glass.ambientBackground
import nl.nanartravel.app.ui.glass.headerGlowColors
import nl.nanartravel.app.ui.glass.HeaderMood
import nl.nanartravel.app.ui.glass.frostedGlass
import nl.nanartravel.app.ui.glass.backdropSource
import nl.nanartravel.app.ui.glass.LocalScreenBackdrop
import nl.nanartravel.app.ui.glass.rememberBackdropState
import nl.nanartravel.app.ui.motion.NanarSprings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import java.time.LocalTime
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion
import nl.nanartravel.app.ui.theme.oneUiRollTransition

private val TopBarHeight = 56.dp
private val PinnedBarHeight = 52.dp
private val TopEdgeFade = 32.dp
private val TopEdgeOverhang = 20.dp
private val ScrolledUnderRange = 40.dp

/** Between the dock and the navigation bar under it, and between the dock and the last list item above it. */
private val DockGap = 12.dp

/**
 * Where a screen reports how tall its dock is right now, in pixels. What floats above the navigation bar for the
 * whole app (the platform alert banner) reads it, so it can sit above the dock instead of on top of it.
 */
val LocalDockHeightSink = staticCompositionLocalOf<MutableIntState?> { null }

/** Lower than this (landscape, split screen) and an open dock would leave no room for the list. */
private val MinHeightForOpenDock = 600.dp

@Composable
fun OneUiViewingInteractionLayout(
    title: String,
    compactTitle: String,
    // The theme is chosen in Settings. Kept so the screens need no change if a top-bar action returns.
    @Suppress("UNUSED_PARAMETER") themeMode: ThemeMode,
    @Suppress("UNUSED_PARAMETER") onCycleTheme: () -> Unit,
    viewingContent: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    pinnedBar: (@Composable () -> Unit)? = null,
    itemSpacing: Dp = 12.dp,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    /** Share of the screen the viewing area takes at least. A screen whose answer is in the list keeps it small. */
    viewingFraction: Float = 0.35f,
    minViewingHeight: Dp = 170.dp,
    headerMood: HeaderMood = HeaderMood.CALM,
    hourOfDay: Int = LocalTime.now().hour,
    /** Colour from the screen's content for the glow low on the screen, behind the dock and the bar (G4). */
    footGlow: Color? = null,
    /**
     * The screen's main controls, docked above the navigation bar where a thumb reaches them, with the list scrolling
     * under them. `collapsed` is true once the list is scrolled away from its top, or when the screen is too low to
     * spare the room: the dock then shows its short form. `expand` scrolls back to the top, which opens it again.
     */
    bottomDock: (@Composable (collapsed: Boolean, expand: () -> Unit) -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val c = Nanar.colors
    val (targetPrimaryGlow, targetSecondaryGlow) = headerGlowColors(c, headerMood, hourOfDay)
    val primaryGlow by animateColorAsState(targetPrimaryGlow, NanarSprings.calm(), label = "headerPrimaryGlow")
    val secondaryGlow by animateColorAsState(targetSecondaryGlow, NanarSprings.calm(), label = "headerSecondaryGlow")
    val foot by animateColorAsState(footGlow ?: c.ambientAmber, NanarSprings.calm(), label = "footGlow")
    val listState = rememberLazyListState()
    val layoutDirection = LocalLayoutDirection.current
    val safeArea = WindowInsets.safeDrawing.asPaddingValues()
    val bottomClearance = floatingBarClearance()
    // What scrolls on this screen, recorded so the glass floating over it (title edge, dock) can blur it.
    val listBackdrop = rememberBackdropState()
    val dockHeightSink = LocalDockHeightSink.current
    // The light on every glass edge sweeps as this screen scrolls. Rows are counted as about 300 px each: precise
    // enough for light, and it never needs to measure them.
    val glassLight = LocalGlassLight.current
    DisposableEffect(listState, glassLight) {
        val source = { listState.firstVisibleItemIndex * 300f + listState.firstVisibleItemScrollOffset }
        glassLight.scrollSource = source
        onDispose { if (glassLight.scrollSource === source) glassLight.scrollSource = { 0f } }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val topBarBottom = safeArea.calculateTopPadding() + TopBarHeight
        val pinnedHeight = if (pinnedBar != null) PinnedBarHeight else 0.dp
        val viewingHeight = (maxHeight * viewingFraction).coerceIn(topBarBottom + minViewingHeight, topBarBottom + 300.dp)

        // The tallest the dock has been. The list always leaves that much room at its end, so the dock folding and
        // unfolding never changes how far the list can scroll (which would fold it again, and so on).
        var dockPx by remember { mutableIntStateOf(0) }
        val density = androidx.compose.ui.platform.LocalDensity.current
        val dockClearance = if (bottomDock != null) with(density) { dockPx.toDp() } + DockGap else 0.dp
        val hysteresisPx = with(density) { 28.dp.toPx() }
        var isDockCompact by rememberSaveable { mutableStateOf(false) }
        val dockScrollConnection = remember(listState, hysteresisPx) {
            object : NestedScrollConnection {
                var accumulatedScrollPx = 0f

                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    val dy = available.y
                    if (dy < 0f && !isDockCompact) {
                        accumulatedScrollPx = (accumulatedScrollPx - dy).coerceAtLeast(0f)
                        val pastTop = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 40
                        if (pastTop && accumulatedScrollPx >= hysteresisPx) {
                            isDockCompact = true
                            accumulatedScrollPx = 0f
                        }
                    } else if (dy > 0f && isDockCompact) {
                        accumulatedScrollPx = (accumulatedScrollPx + dy).coerceAtLeast(0f)
                        if (accumulatedScrollPx >= hysteresisPx) {
                            isDockCompact = false
                            accumulatedScrollPx = 0f
                        }
                    } else if (dy != 0f) {
                        accumulatedScrollPx = 0f
                    }
                    return Offset.Zero
                }
            }
        }
        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 20 }
                .collect { atTop ->
                    if (atTop) {
                        isDockCompact = false
                        dockScrollConnection.accumulatedScrollPx = 0f
                    }
                }
        }
        val dockScope = rememberCoroutineScope()
        val tooLowForOpenDock = maxHeight < MinHeightForOpenDock

        var viewingItemPx by remember { mutableIntStateOf(0) }
        val viewingScrollPx = remember(listState) {
            {
                if (listState.firstVisibleItemIndex == 0) {
                    listState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    Float.MAX_VALUE
                }
            }
        }

        val listBox: @Composable () -> Unit = {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = safeArea.calculateStartPadding(layoutDirection) + ScreenMargin,
                    end = safeArea.calculateEndPadding(layoutDirection) + ScreenMargin,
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(dockScrollConnection)
                // The glow is recorded too: it is what gives the glass over it its colour.
                .backdropSource(listBackdrop)
                .ambientBackground(c, primaryGlow, secondaryGlow, foot),
        ) {
            if (onRefresh != null) {
                OneUiPullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    listBox()
                }
            } else {
                listBox()
            }
        }

        val edgeHeight = topBarBottom + pinnedHeight + TopEdgeOverhang
        val scrolledUnderRangePx = with(androidx.compose.ui.platform.LocalDensity.current) { ScrolledUnderRange.toPx() }
        val topFadeStop = (edgeHeight - TopEdgeFade) / edgeHeight
        // The list melts into a blur where it scrolls under the title, as it does under the navigation bar.
        val topEdgeMask = remember(topFadeStop) {
            Brush.verticalGradient(0f to Color.Black, topFadeStop to Color.Black, 1f to Color.Transparent)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(edgeHeight)
                .frostedGlass(
                    backdrop = listBackdrop,
                    shape = RectangleShape,
                    tint = c.edgeTint,
                    fallbackTint = c.canvas.copy(alpha = 0.92f),
                    blurRadius = 16.dp,
                    mask = topEdgeMask,
                    alpha = { (viewingScrollPx() / scrolledUnderRangePx).coerceIn(0f, 1f) },
                ),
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
            ) {
                pinnedBar()
            }
        }

        if (bottomDock != null) {
            // The list fades away under the dock, as it does under the title: without this, slivers of the journeys
            // show in the gap between the dock and the navigation bar.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomClearance + DockGap * 2)
                    .drawWithCache {
                        // Solid by the time it reaches the dock's lower edge: the upper part is behind the dock,
                        // which draws its own glass over it, and below the dock nothing of the list should show.
                        val brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.24f to c.canvas.copy(alpha = 0.96f),
                            1f to c.canvas,
                        )
                        onDrawBehind { drawRect(brush) }
                    },
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = safeArea.calculateStartPadding(layoutDirection) + ScreenMargin,
                        end = safeArea.calculateEndPadding(layoutDirection) + ScreenMargin,
                        // Just above the floating navigation bar.
                        bottom = bottomClearance - DockGap,
                    )
                    .onSizeChanged {
                        dockPx = max(dockPx, it.height)
                        dockHeightSink?.intValue = it.height
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                CompositionLocalProvider(LocalScreenBackdrop provides listBackdrop) {
                    bottomDock(isDockCompact || tooLowForOpenDock) {
                        isDockCompact = false
                        dockScrollConnection.accumulatedScrollPx = 0f
                        dockScope.launch { listState.animateScrollToItem(0) }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = safeArea.calculateTopPadding())
                .height(TopBarHeight)
                .padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .semantics { heading() }
                        .graphicsLayer {
                            val fraction = viewingScrollPx() / max(viewingItemPx, 1)
                            alpha = (1f - (fraction - 0.5f) / 0.25f).coerceIn(0f, 1f)
                        },
                )
                Text(
                    text = compactTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clearAndSetSemantics {}
                        .graphicsLayer {
                            val fraction = viewingScrollPx() / max(viewingItemPx, 1)
                            alpha = ((fraction - 0.7f) / 0.25f).coerceIn(0f, 1f)
                        },
                )
            }
        }
    }
}

/**
 * The big centred content of a viewing area, like "All alarms are off" in One UI's Clock.
 *
 * @param rollingTitle set for a ticking [title] such as a countdown, so only its changed digits move.
 * @param status shown as a capsule below the title, usually a [StatusBadge].
 */
@Composable
fun OneUiHero(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
    eyebrowIcon: ImageVector? = null,
    eyebrowIconTint: Color = Nanar.colors.textSecondary,
    dataSource: nl.nanartravel.app.data.repository.DataSourceStatus? = null,
    subtitle: String? = null,
    rollingTitle: Boolean = false,
    onClick: (() -> Unit)? = null,
    status: (@Composable () -> Unit)? = null,
) {
    val c = Nanar.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.oneUiBouncyClickable(onClick, CardShape, OneUiMotion.CardPressedScale)
                } else {
                    Modifier.clip(CardShape)
                },
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (eyebrowIcon != null) {
                Icon(
                    imageVector = eyebrowIcon,
                    contentDescription = null,
                    tint = eyebrowIconTint,
                    modifier = Modifier.size(15.dp),
                )
            }
            // Measured last, so the data source pill keeps its room and a long eyebrow shrinks instead.
            OneUiRollingText(
                text = eyebrow,
                style = MaterialTheme.typography.labelLarge,
                color = c.textSecondary,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (dataSource != null) {
                DataSourcePill(status = dataSource)
            }
        }

        if (rollingTitle) {
            OneUiRollingText(
                text = title,
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 42.sp),
                color = c.textPrimary,
            )
        } else {
            AnimatedContent(
                targetState = title,
                transitionSpec = { oneUiRollTransition() },
                label = "heroTitle",
                modifier = Modifier.fillMaxWidth(),
            ) { shown ->
                // Long station names shrink to fit instead of being cut off.
                BasicText(
                    text = shown,
                    style = MaterialTheme.typography.displayMedium.merge(
                        TextStyle(color = c.textPrimary, textAlign = TextAlign.Center, fontFeatureSettings = "tnum"),
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 42.sp, stepSize = 1.sp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (subtitle != null) {
            OneUiRollingText(
                text = subtitle,
                style = MaterialTheme.typography.titleSmall,
                color = c.accent,
            )
        }
        if (status != null) {
            Spacer(Modifier.height(4.dp))
            status()
        }
    }
}

