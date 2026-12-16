package nl.nanartravel.app.ui.updates

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.UpdateStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.updates
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.kit.LiquidSheet
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.sheetInsets
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion

enum class UpdateSheetTab { LATEST, HISTORY }

/**
 * Liquid glass sheet presenting plain-language summaries of the latest update(s)
 * and a toggleable full update history from the Liquid One UI redesign onward.
 */
@Composable
fun UpdateSummarySheet(
    lastSeenVersionCode: Int,
    currentVersionCode: Int,
    onDismiss: () -> Unit,
    initialTab: UpdateSheetTab = UpdateSheetTab.LATEST,
    entries: List<AppUpdateEntry> = AppUpdateHistory.entries,
    origin: Rect? = null,
    originKey: Any? = null,
    originCornerRadius: Dp = Dp.Unspecified,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val u = s.updates
    var activeTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    val scrollState = rememberScrollState()
    LaunchedEffect(activeTab) { scrollState.scrollTo(0) }

    val latestEntries = remember(entries, lastSeenVersionCode, currentVersionCode) {
        UpdateSummaryLogic.updatesFor(entries, lastSeenVersionCode, currentVersionCode)
    }
    val latestSubtitle = when {
        latestEntries.size > 1 -> u.subtitleMultiple(latestEntries.size)
        latestEntries.isNotEmpty() -> u.subtitleSingle(latestEntries.first().versionName)
        else -> u.historySubtitle
    }
    val still = shouldSnapMotion()
    val designStyle = NanarDesign.designStyle
    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = if (activeTab == UpdateSheetTab.LATEST) u.sheetTitle else u.historyTitle,
        origin = origin,
        originKey = originKey,
        originCornerRadius = originCornerRadius,
        footer = {
            val dismissSheet = LocalLiquidSheetDismiss.current
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    if (still) {
                        fadeIn(NanarSprings.calm(true)) togetherWith fadeOut(NanarSprings.calm(true))
                    } else {
                        (fadeIn(NanarSprings.calm(designStyle)) + scaleIn(NanarSprings.fluidMorph(designStyle), initialScale = 0.96f)) togetherWith
                            (fadeOut(NanarSprings.calm(designStyle)) + scaleOut(NanarSprings.fluidMorph(designStyle), targetScale = 0.96f))
                    }
                },
                label = "updateFooter",
            ) { tab ->
                if (tab == UpdateSheetTab.LATEST) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LiquidButton(
                            text = u.viewHistory,
                            onClick = { activeTab = UpdateSheetTab.HISTORY },
                            style = LiquidButtonStyle.Glass,
                            modifier = Modifier.weight(1f),
                        )
                        LiquidButton(
                            text = u.gotIt,
                            onClick = dismissSheet,
                            style = LiquidButtonStyle.Ink,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    LiquidButton(
                        text = u.close,
                        onClick = dismissSheet,
                        style = LiquidButtonStyle.Ink,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp),
                    )
                }
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(scrollState).padding(horizontal = 12.dp).sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(40.dp).clip(Capsule).background(c.signalContainer, Capsule),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.signal, modifier = Modifier.size(20.dp))
                }
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(NanarSprings.calm(designStyle, still)) togetherWith fadeOut(NanarSprings.calm(designStyle, still)) },
                    modifier = Modifier.weight(1f),
                    label = "updateHeader",
                ) { tab ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (tab == UpdateSheetTab.LATEST) u.sheetTitle else u.historyTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = c.textPrimary,
                        )
                        Text(
                            text = if (tab == UpdateSheetTab.HISTORY) u.historySubtitle else latestSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                }
            }
            LiquidSegmented(
                options = UpdateSheetTab.entries,
                selected = activeTab,
                label = { if (it == UpdateSheetTab.LATEST) u.tabLatest else u.tabHistory },
                onSelect = { activeTab = it },
            )
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    if (still) {
                        fadeIn(NanarSprings.calm(true)) togetherWith fadeOut(NanarSprings.calm(true))
                    } else {
                        val dir = if (targetState == UpdateSheetTab.HISTORY) 1 else -1
                        (slideInHorizontally(NanarSprings.fluidMorph(designStyle)) { it / 6 * dir } + fadeIn(NanarSprings.calm(designStyle))) togetherWith
                            (slideOutHorizontally(NanarSprings.fluidMorph(designStyle)) { -it / 6 * dir } + fadeOut(NanarSprings.calm(designStyle)))
                    }
                },
                label = "updateEntries",
            ) { tab ->
                val tabEntries = if (tab == UpdateSheetTab.LATEST) latestEntries else entries
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    tabEntries.forEach { entry ->
                        UpdateEntryCard(
                            entry = entry,
                            isCurrent = entry.versionCode == currentVersionCode,
                            language = s.language,
                            u = u,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
@Composable
private fun UpdateEntryCard(
    entry: AppUpdateEntry,
    isCurrent: Boolean,
    language: AppLanguage,
    u: UpdateStrings,
) {
    val c = NanarDesign.colors
    LiquidCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = entry.versionName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
                modifier = Modifier
                    .clip(Capsule)
                    .background(c.cardElevated, Capsule)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            if (isCurrent) {
                Text(
                    text = u.currentBadge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.onSignalContainer,
                    modifier = Modifier
                        .clip(Capsule)
                        .background(c.signalContainer, Capsule)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = entry.headline(language),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = c.textPrimary,
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            entry.items.forEach { item ->
                UpdateItemRow(item = item, language = language, u = u)
            }
        }
    }
}

@Composable
private fun UpdateItemRow(
    item: UpdateItem,
    language: AppLanguage,
    u: UpdateStrings,
) {
    val c = NanarDesign.colors
    val (badgeLabel, badgeBg, badgeFg) = when (item.kind) {
        UpdateKind.NEW -> Triple(u.newBadge, c.onTimeContainer, c.onOnTimeContainer)
        UpdateKind.IMPROVED -> Triple(u.improvedBadge, c.signalContainer, c.onSignalContainer)
        UpdateKind.FIXED -> Triple(u.fixedBadge, c.amberContainer, c.onAmberContainer)
    }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = badgeLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = badgeFg,
            modifier = Modifier
                .clip(Capsule)
                .background(badgeBg, Capsule)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        Text(
            text = item.title(language),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = c.textPrimary,
        )
        Text(
            text = item.detail(language),
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary,
        )
    }
}
