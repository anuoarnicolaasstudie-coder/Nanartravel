package nl.nanartravel.app.ui.components

import nl.nanartravel.app.ui.motion.NanarSprings
import androidx.compose.animation.animateContentSize
import nl.nanartravel.app.ui.glass.GlassDepth
import nl.nanartravel.app.ui.glass.liquidGlass
import nl.nanartravel.app.ui.glass.frostedGlass
import nl.nanartravel.app.ui.glass.BackdropState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import nl.nanartravel.app.alerts.PlatformAlert
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.util.hhmm

enum class AppTab(
    val titleNl: String,
    val titleEn: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    PLANNER("Reisplanner", "Planner", Icons.Outlined.Explore, Icons.Rounded.Explore),
    DEPARTURES("Vertrektijden", "Departures", Icons.Outlined.Schedule, Icons.Rounded.WatchLater),
    SAVED("Opgeslagen", "Saved", Icons.Outlined.BookmarkBorder, Icons.Rounded.Bookmark),
    SETTINGS("Instellingen", "Settings", Icons.Outlined.Settings, Icons.Rounded.Settings);

    fun title(strings: AppStrings): String = when (this) {
        PLANNER -> strings.tabPlanner
        DEPARTURES -> strings.tabDepartures
        SAVED -> strings.tabSaved
        SETTINGS -> strings.tabSettings
    }
}

private val FloatingBarHeight = 62.dp
private val AddButtonSize = 56.dp
private val FloatingBarGap = 8.dp
private val FloatingBarMaxWidth = 360.dp
private val EdgeFadeOverhang = 44.dp

private val FloatingBarInsets
    @Composable get() = WindowInsets.navigationBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

/** Free space a list needs below its last item to scroll clear of the floating bar. */
@Composable
fun floatingBarClearance(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + FloatingBarHeight + FloatingBarGap + 20.dp

/**
 * One UI's floating navigation bar: a frosted capsule over the content with a selection capsule that
 * glides between the tabs, and an optional round action button beside it (see Samsung Health).
 */
@Composable
fun OneUiFloatingBar(
    currentTab: AppTab,
    savedAlertCount: Int,
    onSelectTab: (AppTab) -> Unit,
    backdrop: BackdropState,
    showAddRoute: Boolean,
    onAddRoute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val tabs = AppTab.entries
    val capsulePosition by animateFloatAsState(
        targetValue = tabs.indexOf(currentTab).toFloat(),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "floatingBarCapsule",
    )
    val addProgressState = animateFloatAsState(
        targetValue = if (showAddRoute) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
        label = "addRouteButton",
    )
    val composeAddButton by remember(showAddRoute) {
        derivedStateOf { showAddRoute || addProgressState.value > 0.005f }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(FloatingBarInsets)
            .padding(start = ScreenMargin, end = ScreenMargin, bottom = FloatingBarGap),
        horizontalAlignment = Alignment.End,
    ) {
        // Floats above the bar rather than beside it, so the tabs never move under the thumb.
        if (composeAddButton) {
            PressableSurface(
                onClick = onAddRoute,
                shape = PillShape,
                color = Color.Transparent,
                enabled = showAddRoute,
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val p = addProgressState.value.coerceIn(0f, 1f)
                        val gapPx = 8.dp.roundToPx()
                        val placeable = measurable.measure(constraints)
                        val slotHeight = ((gapPx + placeable.height) * p).roundToInt()
                        layout(placeable.width, slotHeight) {
                            placeable.placeRelative(0, slotHeight - placeable.height - gapPx)
                        }
                    }
                    .size(AddButtonSize)
                    .graphicsLayer {
                        val p = addProgressState.value.coerceIn(0f, 1f)
                        val s = 0.65f + 0.35f * p
                        scaleX = s
                        scaleY = s
                    }
                    .liquidGlass(c, backdrop, PillShape, GlassDepth.Panel, alpha = { addProgressState.value }),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = currentStrings.addRouteLabel,
                    tint = c.textPrimary,
                    modifier = Modifier
                        .size(28.dp)
                        .graphicsLayer { alpha = addProgressState.value.coerceIn(0f, 1f) },
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = FloatingBarMaxWidth)
                .height(FloatingBarHeight)
                // The navigation bar: chrome glass, with the rim lens.
                .liquidGlass(c, backdrop, PillShape, GlassDepth.Chrome)
                .padding(5.dp)
                .drawBehind {
                    val segment = size.width / tabs.size
                    val position = if (layoutDirection == LayoutDirection.Rtl) tabs.lastIndex - capsulePosition else capsulePosition
                    drawRoundRect(
                        color = c.glassSelected,
                        topLeft = Offset(segment * position, 0f),
                        size = Size(segment, size.height),
                        cornerRadius = CornerRadius(size.height / 2f),
                    )
                }
                .selectableGroup(),
        ) {
            tabs.forEach { tab ->
                FloatingBarTab(
                    tab = tab,
                    selected = tab == currentTab,
                    badgeCount = if (tab == AppTab.SAVED) savedAlertCount else 0,
                    onClick = { onSelectTab(tab) },
                )
            }
        }
    }
}

@Composable
private fun RowScope.FloatingBarTab(
    tab: AppTab,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
) {
    val c = Nanar.colors
    val s = currentStrings
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .oneUiBouncy(interactionSource)
            .clip(PillShape)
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
                tint = c.textPrimary,
                modifier = Modifier.size(24.dp),
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-3).dp)
                        .widthIn(min = 16.dp)
                        .height(16.dp)
                        .background(c.amber, PillShape)
                        .padding(horizontal = 4.dp)
                        .semantics { contentDescription = s.routesWithAlerts(badgeCount) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (c.isDark) Color.Black else Color.White,
                        maxLines = 1,
                    )
                }
            }
        }
        // Shrinks instead of truncating when a large system font doesn't fit the tab.
        BasicText(
            text = tab.title(s),
            style = MaterialTheme.typography.labelMedium.copy(
                color = c.textPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
        )
    }
}

/**
 * Melts content into a soft blur where it scrolls under the floating bar, so the bar never sits on a
 * hard edge of half-covered text.
 */
@Composable
fun FloatingBarEdgeFade(backdrop: BackdropState, modifier: Modifier = Modifier) {
    val c = Nanar.colors
    val mask = remember { Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Black) }
    val height = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        FloatingBarHeight + FloatingBarGap + EdgeFadeOverhang
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .frostedGlass(
                backdrop = backdrop,
                shape = RectangleShape,
                tint = c.edgeTint,
                fallbackTint = c.canvas,
                blurRadius = 16.dp,
                mask = mask,
            ),
    )
}

/** Floating amber notice shown when an alert-enabled saved route has a platform change. */
@Composable
fun PlatformAlertBanner(
    alert: PlatformAlert?,
    onDismiss: () -> Unit,
    backdrop: BackdropState,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val s = currentStrings
    // Keeps the text on screen while the banner animates away after the alert has cleared.
    val lastAlert = remember { mutableStateOf(alert) }
    SideEffect { if (alert != null) lastAlert.value = alert }

    AnimatedVisibility(
        visible = alert != null,
        // Springs, so a banner that comes and goes quickly turns around mid-motion instead of restarting.
        enter = fadeIn(NanarSprings.calm()) +
            expandVertically(NanarSprings.fluidMorph(), expandFrom = Alignment.Bottom, clip = false),
        exit = fadeOut(NanarSprings.calm()) +
            shrinkVertically(NanarSprings.fluidMorph(), shrinkTowards = Alignment.Bottom, clip = false),
        modifier = modifier,
    ) {
        val shown = alert ?: lastAlert.value ?: return@AnimatedVisibility
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = ScreenMargin, end = ScreenMargin, bottom = 10.dp)
                // A second alert with a longer text grows the banner instead of snapping it taller.
                .animateContentSize(NanarSprings.fluidMorph())
                .liquidGlass(
                    colors = c,
                    backdrop = backdrop,
                    shape = CardShape,
                    depth = GlassDepth.Panel,
                    tint = c.amberContainer.copy(alpha = 0.86f),
                    fallbackTint = c.amberContainer,
                )
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconDisc(
                icon = Icons.Rounded.WarningAmber,
                tint = if (c.isDark) Color.Black else Color.White,
                container = c.amber,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = s.platformChangeTitle(shown.routeLabel),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = c.onAmberContainer,
                )
                Text(
                    text = s.platformChangeText(shown.lineName, shown.direction, shown.time.hhmm(), shown.newPlatform, shown.oldPlatform),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onAmberContainer,
                )
            }
            OneUiIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = s.dismissAlert,
                onClick = onDismiss,
                tint = c.onAmberContainer,
            )
        }
    }
}
