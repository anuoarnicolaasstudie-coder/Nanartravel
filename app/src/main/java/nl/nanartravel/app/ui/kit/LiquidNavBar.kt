package nl.nanartravel.app.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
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

/** Velocity-based horizontal stretch and area-preserving vertical squash for the lens droplet. */
internal fun lensStretchForVelocity(velocityTabsPerSec: Float): Pair<Float, Float> {
    val speed = abs(velocityTabsPerSec).coerceIn(0f, 12f)
    val stretchX = 1f + (speed * 0.045f).coerceAtMost(0.42f)
    val squashY = 1f / sqrt(stretchX)
    return stretchX to squashY
}

/**
 * Liquid One UI floating navigation bar (`Chrome` capsule + `Lens` droplet that magnifies the active
 * icon, stretches with velocity, scrubs across tabs with a haptic tick, and lifts on long press),
 * plus an optional floating Add action button above it on the Saved tab.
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
) {
    val colors = NanarDesign.colors
    val ls = currentLiquidStrings
    val s = currentStrings
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    val tabs = LiquidTab.entries
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentOnSelect by rememberUpdatedState(onSelectTab)
    val scope = rememberCoroutineScope()

    val lensAnim = remember { Animatable(tabs.indexOf(currentTab).toFloat()) }
    var scrubbing by remember { mutableStateOf(false) }
    var lifted by remember { mutableStateOf(false) }
    var scrubVelocity by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(currentTab, scrubbing) {
        if (!scrubbing) {
            val target = tabs.indexOf(currentTab).toFloat()
            val distance = abs(target - lensAnim.value)
            scrubVelocity = distance * 6f
            lensAnim.animateTo(target, NanarSprings.bouncy())
            scrubVelocity = 0f
        }
    }

    val addProgress by animateFloatAsState(
        targetValue = if (showAddRoute) 1f else 0f,
        animationSpec = NanarSprings.fluidMorph(),
        label = "addRouteButton",
    )
    val composeAddButton by remember(showAddRoute) {
        derivedStateOf { showAddRoute || addProgress > 0.005f }
    }
    val liftScale by animateFloatAsState(
        targetValue = if (lifted) 1.04f else 1f,
        animationSpec = NanarSprings.bouncy(),
        label = "navLift",
    )
    val addInteraction = remember { MutableInteractionSource() }
    val addPress = rememberLiquidPressState()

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
                    .onGloballyPositioned { onAddBoundsChanged(it.boundsInRoot()) }
                    .tactile(addInteraction, TactileSize.Control, liquidPress = addPress)
                    .liquid(liquidState) {
                        material(LiquidMaterial.Panel)
                        shape = Capsule
                        tint = colors.panelTint
                        fallbackTint = colors.panelTint.copy(alpha = 0.94f)
                        alpha = addProgress
                        press = addPress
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
                    modifier = Modifier.size(28.dp).graphicsLayer { alpha = addProgress.coerceIn(0f, 1f) },
                )
            }
        }

        val (stretchX, squashY) = lensStretchForVelocity(scrubVelocity)
        val activeSpring = lensAnim.isRunning || scrubbing || lifted

        BoxWithConstraints(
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
                .pointerInput(tabs, isRtl) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val width = size.width.toFloat()
                        var isScrub = false
                        var lastTab = currentTab
                        var lastPos = lensAnim.value
                        var lastTime = down.uptimeMillis
                        val holdJob = scope.launch {
                            delay(350L)
                            if (!isScrub) {
                                lifted = true
                                envelope?.perform(NanarHaptic.Threshold) ?: haptics.perform(NanarHaptic.Threshold)
                            }
                        }
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val dx = change.position.x - down.position.x
                                if (!isScrub && abs(dx) > viewConfiguration.touchSlop) {
                                    isScrub = true
                                    scrubbing = true
                                    holdJob.cancel()
                                }
                                if (isScrub) {
                                    change.consume()
                                    val pos = scrubLensPosition(change.position.x, width, tabs.size, isRtl)
                                    val dt = ((change.uptimeMillis - lastTime).coerceAtLeast(1L)) / 1000f
                                    scrubVelocity = (pos - lastPos) / dt
                                    lastPos = pos
                                    lastTime = change.uptimeMillis
                                    scope.launch { lensAnim.snapTo(pos) }
                                    val nextTab = tabs[scrubTabIndex(change.position.x, width, tabs.size, isRtl)]
                                    if (nextTab != lastTab) {
                                        lastTab = nextTab
                                        envelope?.perform(NanarHaptic.Press) ?: haptics.perform(NanarHaptic.Press)
                                        currentOnSelect(nextTab)
                                    }
                                }
                            }
                        } finally {
                            holdJob.cancel()
                            scrubbing = false
                            lifted = false
                            scrubVelocity = 0f
                        }
                    }
                },
        ) {
            val innerWidth = maxWidth - 10.dp
            val segWidth = innerWidth / tabs.size
            val density = LocalDensity.current

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquid(liquidState) {
                        material(LiquidMaterial.Chrome)
                        shape = Capsule
                        tint = colors.chromeTint
                        fallbackTint = colors.chromeTint.copy(alpha = 0.94f)
                        edge = if (lifted) 0.24f else LiquidMaterial.Chrome.edge
                    },
            )
            Box(
                modifier = Modifier
                    .padding(5.dp)
                    .fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset((lensAnim.value * with(density) { segWidth.toPx() }).roundToInt(), 0)
                        }
                        .width(segWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = stretchX
                            scaleY = squashY
                        }
                        .liquid(liquidState) {
                            material(LiquidMaterial.Lens)
                            shape = Capsule
                            tint = if (colors.isDark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.88f)
                            fallbackTint = if (colors.isDark) Color(0xFF2E2E35) else Color.White
                            edge = if (lifted) 0.26f else LiquidMaterial.Lens.edge
                        },
                )
                Row(
                    modifier = Modifier.fillMaxSize().selectableGroup(),
                ) {
                    tabs.forEach { tab ->
                        LiquidNavTabItem(
                            tab = tab,
                            selected = tab == currentTab,
                            badgeCount = if (tab == LiquidTab.SAVED) savedAlertCount else 0,
                            onClick = { onSelectTab(tab) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.LiquidNavTabItem(
    tab: LiquidTab,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
) {
    val colors = NanarDesign.colors
    val s = currentStrings
    val interactionSource = remember { MutableInteractionSource() }
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = NanarSprings.bouncy(),
        label = "tabIconScale",
    )

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .tactile(interactionSource, TactileSize.Control)
            .clip(Capsule)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            Icon(
                imageVector = if (selected) tab.selectedIcon else tab.icon,
                contentDescription = null,
                tint = if (selected) colors.textPrimary else colors.textSecondary,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-3).dp)
                        .widthIn(min = 16.dp)
                        .height(16.dp)
                        .background(colors.amber, Capsule)
                        .padding(horizontal = 4.dp)
                        .semantics { contentDescription = s.routesWithAlerts(badgeCount) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.onInk,
                        maxLines = 1,
                    )
                }
            }
        }
        BasicText(
            text = tab.title(s),
            style = MaterialTheme.typography.labelMedium.copy(
                color = if (selected) colors.textPrimary else colors.textSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
        )
    }
}
