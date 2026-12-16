package nl.nanartravel.app.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.blurredBadgeBg
import nl.nanartravel.app.ui.design.blurredBadgeFg
import nl.nanartravel.app.ui.design.blurredPillActiveBorder
import nl.nanartravel.app.ui.design.blurredPillActiveFill
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.liquid.LiquidLensSpec
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.liquid.rememberLiquidPressState
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.motion.springFrameRate
import nl.nanartravel.app.ui.motion.tactile

/** Navigation tabs for Nanartravel 1.0 Liquid One UI. */
enum class LiquidTab(
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    PLANNER(Icons.Outlined.Explore, Icons.Rounded.Explore),
    DEPARTURES(Icons.Outlined.Schedule, Icons.Rounded.WatchLater),
    SAVED(Icons.Outlined.BookmarkBorder, Icons.Rounded.Bookmark),
    SETTINGS(Icons.Outlined.Settings, Icons.Rounded.Settings);

    fun title(strings: AppStrings): String = when (this) {
        PLANNER -> strings.tabPlanner
        DEPARTURES -> strings.tabDepartures
        SAVED -> strings.tabSaved
        SETTINGS -> strings.tabSettings
    }
}

private val NavBarHeight = 62.dp
private val AddButtonSize = 56.dp
private val NavBarGap = 8.dp
private val NavBarMaxWidth = 360.dp

private val NavBarInsets
    @Composable get() = WindowInsets.navigationBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

@Composable
fun liquidNavBarClearance(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + NavBarHeight + NavBarGap + 20.dp

/** Maps a horizontal pointer coordinate [fingerX] within [barWidthPx] to a tab index `0..tabCount-1`. */
internal fun scrubTabIndex(
    fingerX: Float,
    barWidthPx: Float,
    tabCount: Int,
    isRtl: Boolean = false,
): Int {
    if (tabCount <= 1 || barWidthPx <= 0f) return 0
    val frac = (fingerX / barWidthPx).coerceIn(0f, 0.9999f)
    val logical = if (isRtl) 1f - frac else frac
    return (logical * tabCount).toInt().coerceIn(0, tabCount - 1)
}

/** Continuous lens droplet center position `0f..(tabCount-1)` clamped to the bar ends. */
internal fun scrubLensPosition(
    fingerX: Float,
    barWidthPx: Float,
    tabCount: Int,
    isRtl: Boolean = false,
): Float {
    if (tabCount <= 1 || barWidthPx <= 0f) return 0f
    val frac = (fingerX / barWidthPx).coerceIn(0f, 1f)
    val logical = if (isRtl) 1f - frac else frac
    return (logical * tabCount - 0.5f).coerceIn(0f, (tabCount - 1).toFloat())
}

/**
 * Computes the active lens bubble bounds in nav bar local pixels. Width grows up to +35% with
 * `abs(velocityTabsPerSec)` toward the leading edge so the trailing edge lags, clamped inside
 * `[insetPx, insetPx + tabCount * segWidthPx]`.
 */
internal fun lensRectFor(
    position: Float,
    velocityTabsPerSec: Float,
    segWidthPx: Float,
    heightPx: Float,
    tabCount: Int,
    isRtl: Boolean = false,
    insetPx: Float = 0f,
): Rect {
    if (tabCount <= 0 || segWidthPx <= 0f || heightPx <= 0f) return Rect.Zero
    val clampedPos = position.coerceIn(0f, (tabCount - 1).toFloat())
    val minX = insetPx
    val maxX = insetPx + tabCount * segWidthPx
    val logicalStart = if (isRtl) (tabCount - 1 - clampedPos) else clampedPos
    val restLeft = insetPx + logicalStart * segWidthPx
    val restRight = restLeft + segWidthPx
    val extraFraction = (abs(velocityTabsPerSec) * 0.045f).coerceAtMost(0.35f)
    val extraPx = segWidthPx * extraFraction
    val screenDir = if (isRtl) -velocityTabsPerSec else velocityTabsPerSec
    val rawLeft = if (screenDir < 0f) restLeft - extraPx else restLeft
    val rawRight = if (screenDir > 0f) restRight + extraPx else restRight
    val left = rawLeft.coerceIn(minX, maxX)
    val right = rawRight.coerceIn(left, maxX)
    return Rect(left, insetPx, right, insetPx + heightPx)
}

private class NavScrubRef {
    var scrubbing: Boolean = false
    var pointerVelocity: Float = 0f
    var releaseVelocity: Float = 0f
}

/**
 * Liquid One UI floating navigation bar (`Chrome` capsule with shader-rendered lens bubble that
 * stretches with velocity, scrubs across tabs with a haptic tick, commits on release, and lifts
 * on long press), plus an optional floating Add action button above it on the Saved tab.
 */
@Composable
fun LiquidNavBar(
    currentTab: LiquidTab,
    savedAlertCount: Int,
    onSelectTab: (LiquidTab) -> Unit,
    liquidState: LiquidState?,
    showAddRoute: Boolean,
    onAddRoute: () -> Unit,
    modifier: Modifier = Modifier,
    onAddBoundsChanged: (Rect) -> Unit = {},
    blendState: LiquidState? = null,
    blend: Float = 1f,
) {
    val colors = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val reducedMotion = NanarDesign.reducedMotion
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val ls = currentLiquidStrings
    val s = currentStrings
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    val tabs = LiquidTab.entries
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentOnSelect by rememberUpdatedState(onSelectTab)
    val latestCurrentTab by rememberUpdatedState(currentTab)
    val scope = rememberCoroutineScope()

    val lensAnim = remember { Animatable(tabs.indexOf(currentTab).toFloat()) }
    val scrubRef = remember { NavScrubRef() }
    var isScrubbing by remember { mutableStateOf(false) }
    var lifted by remember { mutableStateOf(false) }

    val snapMotion = reducedMotion || lowPower
    LaunchedEffect(currentTab, snapMotion, designStyle) {
        if (!scrubRef.scrubbing) {
            val v = scrubRef.releaseVelocity
            scrubRef.releaseVelocity = 0f
            val target = tabs.indexOf(currentTab).toFloat()
            if (snapMotion) {
                if (abs(lensAnim.value - target) > 0.0001f) lensAnim.snapTo(target)
            } else if (abs(lensAnim.value - target) > 0.0001f || v != 0f) {
                val glideSpec = NanarSprings.glide<Float>(designStyle)
                if (v != 0f) {
                    lensAnim.animateTo(target, glideSpec, initialVelocity = v)
                } else {
                    lensAnim.animateTo(target, glideSpec)
                }
            }
        }
    }
    val addProgress by animateFloatAsState(
        targetValue = if (showAddRoute) 1f else 0f,
        animationSpec = if (showAddRoute) {
            NanarSprings.liquidBubble(designStyle, snapMotion)
        } else {
            NanarSprings.liquidBubbleClose(designStyle, snapMotion)
        },
        label = "addRouteButton",
    )
    val composeAddButton by remember(showAddRoute) {
        derivedStateOf { showAddRoute || addProgress > 0.005f }
    }
    val liftScale by animateFloatAsState(
        targetValue = if (lifted && !isBlurred) 1.04f else 1f,
        animationSpec = NanarSprings.bouncy(designStyle, snapMotion),
        label = "navLift",
    )
    val addInteraction = remember { MutableInteractionSource() }
    val addPress = rememberLiquidPressState()
    val navInsetPx = with(LocalDensity.current) { 5.dp.toPx() }
    val bubbleLift = if (colors.isDark) 0.12f else 0.55f
    val lensSpec = remember(tabs.size, isRtl, navInsetPx, bubbleLift, snapMotion) {
        LiquidLensSpec(
            rect = { barSize ->
                val vel = when {
                    snapMotion -> 0f
                    scrubRef.scrubbing -> scrubRef.pointerVelocity
                    else -> lensAnim.velocity
                }
                val innerW = (barSize.width - 2f * navInsetPx).coerceAtLeast(0f)
                val innerH = (barSize.height - 2f * navInsetPx).coerceAtLeast(0f)
                lensRectFor(
                    position = lensAnim.value,
                    velocityTabsPerSec = vel,
                    segWidthPx = innerW / tabs.size,
                    heightPx = innerH,
                    tabCount = tabs.size,
                    isRtl = isRtl,
                    insetPx = navInsetPx,
                )
            },
            lift = bubbleLift,
            amount = 1f,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(NavBarInsets)
            .padding(start = 16.dp, end = 16.dp, bottom = NavBarGap),
        horizontalAlignment = Alignment.End,
    ) {
        if (composeAddButton) {
            Box(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val p = addProgress.coerceIn(0f, 1f)
                        val gapPx = 8.dp.roundToPx()
                        val placeable = measurable.measure(constraints)
                        val slotH = ((gapPx + placeable.height) * p).roundToInt()
                        layout(placeable.width, slotH) {
                            placeable.placeRelative(0, slotH - placeable.height - gapPx)
                        }
                    }
                    .size(AddButtonSize)
                    .onPlaced { onAddBoundsChanged(it.boundsInRoot()) }
                    .morphSource("saved_add_route")
                    .graphicsLayer {
                        val p = addProgress.coerceIn(0f, 1.08f)
                        val clamped = p.coerceIn(0f, 1f)
                        val s = when {
                            snapMotion -> 1f
                            isBlurred -> 0.84f + 0.16f * clamped
                            else -> 0.42f + 0.58f * p
                        }
                        scaleX = s
                        scaleY = s
                        translationY = when {
                            snapMotion -> 0f
                            isBlurred -> (1f - clamped) * 10.dp.toPx()
                            else -> (1f - clamped) * 18.dp.toPx()
                        }
                    }
                    .tactile(addInteraction, TactileSize.Control, liquidPress = addPress)
                    .liquid(liquidState) {
                        material(LiquidMaterial.Panel)
                        shape = Capsule
                        tint = colors.panelTint
                        fallbackTint = colors.panelFallback
                        alpha = addProgress
                        press = addPress
                        this.blendState = blendState
                        this.blend = blend
                    }
                    .clip(Capsule)
                    .clickable(
                        enabled = showAddRoute,
                        interactionSource = addInteraction,
                        indication = LocalIndication.current,
                        onClick = onAddRoute,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = s.addRouteLabel,
                    tint = colors.textPrimary,
                    modifier = Modifier
                        .size(28.dp)
                        .graphicsLayer {
                            val clamped = addProgress.coerceIn(0f, 1f)
                            alpha = clamped
                            val iconScale = if (snapMotion) 1f else 0.72f + 0.28f * clamped
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
            }
        }

        val activeSpring = !lowPower && !reducedMotion && (lensAnim.isRunning || isScrubbing || lifted)

        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = NavBarMaxWidth)
                .fillMaxWidth()
                .height(NavBarHeight)
                .springFrameRate(activeSpring)
                .graphicsLayer {
                    scaleX = liftScale
                    scaleY = liftScale
                }
                .semantics { contentDescription = ls.navTabBarDesc }
                .pointerInput(tabs, isRtl, navInsetPx, snapMotion, designStyle) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val innerWidth = (size.width.toFloat() - 2f * navInsetPx).coerceAtLeast(1f)
                        var isScrub = false
                        var pendingTab = latestCurrentTab
                        var lastHapticTab = latestCurrentTab
                        var lastPos = lensAnim.value
                        var lastTime = down.uptimeMillis
                        val holdJob = if (!isBlurred) {
                            scope.launch {
                                delay(350L)
                                if (!isScrub) {
                                    lifted = true
                                    envelope?.perform(NanarHaptic.Threshold) ?: haptics.perform(NanarHaptic.Threshold)
                                }
                            }
                        } else {
                            null
                        }
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val dx = change.position.x - down.position.x
                                if (!isScrub && abs(dx) > viewConfiguration.touchSlop) {
                                    isScrub = true
                                    scrubRef.scrubbing = true
                                    isScrubbing = true
                                    holdJob?.cancel()
                                }
                                if (isScrub) {
                                    change.consume()
                                    val localX = change.position.x - navInsetPx
                                    val pos = scrubLensPosition(localX, innerWidth, tabs.size, isRtl)
                                    val dt = ((change.uptimeMillis - lastTime).coerceAtLeast(1L)) / 1000f
                                    val instVel = ((pos - lastPos) / dt).coerceIn(-12f, 12f)
                                    scrubRef.pointerVelocity = scrubRef.pointerVelocity * 0.4f + instVel * 0.6f
                                    lastPos = pos
                                    lastTime = change.uptimeMillis
                                    scope.launch { lensAnim.snapTo(pos) }
                                    val hoveredTab = tabs[scrubTabIndex(localX, innerWidth, tabs.size, isRtl)]
                                    pendingTab = hoveredTab
                                    if (hoveredTab != lastHapticTab) {
                                        lastHapticTab = hoveredTab
                                        envelope?.perform(NanarHaptic.Press) ?: haptics.perform(NanarHaptic.Press)
                                    }
                                }
                            }
                        } finally {
                            holdJob?.cancel()
                            val releaseVelocity = scrubRef.pointerVelocity
                            scrubRef.scrubbing = false
                            scrubRef.pointerVelocity = 0f
                            isScrubbing = false
                            lifted = false
                            if (isScrub) {
                                if (pendingTab != latestCurrentTab) {
                                    scrubRef.releaseVelocity = releaseVelocity
                                    currentOnSelect(pendingTab)
                                } else {
                                    val target = tabs.indexOf(pendingTab).toFloat()
                                    scope.launch {
                                        if (snapMotion) {
                                            lensAnim.snapTo(target)
                                        } else {
                                            lensAnim.animateTo(
                                                targetValue = target,
                                                animationSpec = NanarSprings.glide(designStyle),
                                                initialVelocity = releaseVelocity,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquid(liquidState) {
                        applyMaterial(LiquidMaterial.Chrome, colors.chromeTint)
                        shape = Capsule
                        fallbackTint = colors.chromeFallback
                        edge = if (lifted && !isBlurred) 0.24f else LiquidMaterial.Chrome.edge
                        lens = if (isBlurred) null else lensSpec
                        this.blendState = blendState
                        this.blend = blend
                    },
            )
            if (isBlurred) {
                val activeFill = colors.blurredPillActiveFill
                val activeBorder = colors.blurredPillActiveBorder
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val innerW = (size.width - 2f * navInsetPx).coerceAtLeast(0f)
                            val innerH = (size.height - 2f * navInsetPx).coerceAtLeast(0f)
                            val pillRect = lensRectFor(
                                position = lensAnim.value,
                                velocityTabsPerSec = 0f,
                                segWidthPx = innerW / tabs.size,
                                heightPx = innerH,
                                tabCount = tabs.size,
                                isRtl = isRtl,
                                insetPx = navInsetPx,
                            )
                            if (pillRect.width > 0f && pillRect.height > 0f) {
                                val r = CornerRadius(pillRect.height * 0.5f)
                                drawRoundRect(
                                    color = activeFill,
                                    topLeft = pillRect.topLeft,
                                    size = pillRect.size,
                                    cornerRadius = r,
                                )
                                drawRoundRect(
                                    color = activeBorder,
                                    topLeft = pillRect.topLeft,
                                    size = pillRect.size,
                                    cornerRadius = r,
                                    style = Stroke(width = 0.75.dp.toPx()),
                                )
                            }
                        },
                )
            }
            Row(
                modifier = Modifier
                    .padding(5.dp)
                    .fillMaxSize()
                    .selectableGroup(),
            ) {
                tabs.forEachIndexed { index, tab ->
                    LiquidNavTabItem(
                        tab = tab,
                        selected = tab == currentTab,
                        emphasis = { (1f - abs(lensAnim.value - index)).coerceIn(0f, 1f) },
                        badgeCount = if (tab == LiquidTab.SAVED) savedAlertCount else 0,
                        onClick = { onSelectTab(tab) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.LiquidNavTabItem(
    tab: LiquidTab,
    selected: Boolean,
    emphasis: () -> Float,
    badgeCount: Int,
    onClick: () -> Unit,
) {
    val colors = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val snapMotion = NanarDesign.reducedMotion || LocalNanarPowerState.current.isLowPowerEffective
    val s = currentStrings
    val interactionSource = remember { MutableInteractionSource() }
    val outlinedPainter = rememberVectorPainter(tab.icon)
    val filledPainter = rememberVectorPainter(tab.selectedIcon)
    val secondaryTint = colors.textSecondary
    val primaryTint = colors.textPrimary
    val inactiveFilter = remember(secondaryTint) { ColorFilter.tint(secondaryTint) }
    val activeFilter = remember(primaryTint) { ColorFilter.tint(primaryTint) }
    val popScale = remember { Animatable(1f) }
    var wasSelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected, snapMotion, designStyle) {
        if (selected && !wasSelected && !snapMotion) {
            popScale.snapTo(if (isBlurred) 0.90f else 0.84f)
            popScale.animateTo(1f, NanarSprings.iconPop(designStyle))
        } else if (snapMotion && popScale.value != 1f) {
            popScale.snapTo(1f)
        }
        wasSelected = selected
    }

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .tactile(interactionSource, TactileSize.Control)
            .clip(Capsule)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        val amp = if (isBlurred) 0.05f else 0.12f
                        val scale = (1f + amp * emphasis().coerceIn(0f, 1f)) * popScale.value
                        scaleX = scale
                        scaleY = scale
                    }
                    .drawBehind {
                        val e = emphasis().coerceIn(0f, 1f)
                        val filter = when {
                            e <= 0.001f -> inactiveFilter
                            e >= 0.999f -> activeFilter
                            else -> ColorFilter.tint(lerp(secondaryTint, primaryTint, e))
                        }
                        if (e < 0.999f) {
                            with(outlinedPainter) {
                                draw(size, alpha = 1f - e, colorFilter = filter)
                            }
                        }
                        if (e > 0.001f) {
                            with(filledPainter) {
                                draw(size, alpha = e, colorFilter = filter)
                            }
                        }
                    },
            )
            if (badgeCount > 0) {
                val badgeBg = if (isBlurred) colors.blurredBadgeBg else colors.amber
                val badgeFg = if (isBlurred) colors.blurredBadgeFg else colors.onInk
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-3).dp)
                        .widthIn(min = 16.dp)
                        .height(16.dp)
                        .background(badgeBg, Capsule)
                        .then(
                            if (isBlurred) {
                                Modifier.border(1.dp, colors.canvas.copy(alpha = 0.7f), Capsule)
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 4.dp)
                        .semantics { contentDescription = s.routesWithAlerts(badgeCount) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        maxLines = 1,
                    )
                }
            }
        }
        BasicText(
            text = tab.title(s),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            ),
            color = { lerp(secondaryTint, primaryTint, emphasis().coerceIn(0f, 1f)) },
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
        )
    }
}
