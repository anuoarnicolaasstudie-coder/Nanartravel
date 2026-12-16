package nl.nanartravel.app.ui.saved

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import nl.nanartravel.app.data.repository.RouteHistoryEntry
import nl.nanartravel.app.data.repository.RouteHistoryRepository
import nl.nanartravel.app.data.repository.RouteHistoryRetention
import nl.nanartravel.app.data.repository.RouteRecommendation
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.nanarChipShape
import nl.nanartravel.app.ui.i18n.currentHistoryStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.relativeDate
import nl.nanartravel.app.ui.i18n.retentionLabel
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile

@Composable
internal fun FrequentRouteRecommendationCard(
    recommendation: RouteRecommendation,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val hs = currentHistoryStrings
    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(Capsule).background(c.signalContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.signal, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = hs.recommendationEyebrow,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = c.signal,
                )
                Text(
                    text = hs.recommendationPrompt(
                        recommendation.from.shortName,
                        recommendation.to.shortName,
                        recommendation.count,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textPrimary,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidButton(
                text = hs.recommendationAccept,
                onClick = onAccept,
                style = LiquidButtonStyle.Ink,
                size = LiquidButtonSize.S,
                modifier = Modifier.weight(1f),
            )
            LiquidButton(
                text = hs.recommendationDismiss,
                onClick = onDismiss,
                style = LiquidButtonStyle.Glass,
                size = LiquidButtonSize.S,
            )
        }
    }
}

@Composable
internal fun RouteHistoryHeaderRow(
    count: Int,
    isFull: Boolean,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val hs = currentHistoryStrings
    val still = NanarDesign.reducedMotion || LocalNanarPowerState.current.isLowPowerEffective
    val typo = MaterialTheme.typography
    val badgeStyle = remember(typo) { typo.labelSmall.copy(fontFeatureSettings = "tnum") }
    val badgeBg by animateColorAsState(if (isFull) c.amberContainer else c.cardElevated, NanarSprings.calm(designStyle, still), label = "histBadgeBg")
    val badgeFg by animateColorAsState(if (isFull) c.onAmberContainer else c.textSecondary, NanarSprings.calm(designStyle, still), label = "histBadgeFg")
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = hs.sectionTitle,
                style = MaterialTheme.typography.labelLarge,
                color = c.textSecondary,
            )
            Box(
                modifier = Modifier
                    .clip(Capsule)
                    .background(badgeBg)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = hs.countBadge(count, RouteHistoryRepository.MAX_HISTORY_ROUTES),
                    style = badgeStyle,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeFg,
                )
            }
        }
        AnimatedVisibility(
            visible = count > 0,
            enter = fadeIn(NanarSprings.calm(designStyle, still)) + scaleIn(NanarSprings.fluidMorph(designStyle, still), initialScale = 0.9f),
            exit = fadeOut(NanarSprings.calm(designStyle, still)) + scaleOut(NanarSprings.fluidMorph(designStyle, still), targetScale = 0.9f),
        ) {
            LiquidButton(
                text = hs.clearAll,
                onClick = onClearAll,
                style = LiquidButtonStyle.Plain,
                size = LiquidButtonSize.S,
                contentColor = c.textSecondary,
            )
        }
    }
}

@Composable
internal fun RouteHistoryRetentionCard(
    retention: RouteHistoryRetention,
    onSelectRetention: (RouteHistoryRetention) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val hs = currentHistoryStrings
    LiquidCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
            Text(text = hs.retentionTitle, style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        }
        Spacer(Modifier.height(8.dp))
        LiquidSegmented(
            options = RouteHistoryRetention.entries,
            selected = retention,
            label = { hs.retentionLabel(it) },
            onSelect = onSelectRetention,
        )
    }
}

@Composable
internal fun RouteHistoryFullNoticeCard(
    retention: RouteHistoryRetention,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val hs = currentHistoryStrings
    LiquidCard(modifier = modifier.fillMaxWidth(), color = c.amberContainer) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = c.onAmberContainer,
                modifier = Modifier.padding(top = 2.dp).size(22.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = hs.fullTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = c.onAmberContainer,
                )
                Text(
                    text = hs.fullMessage(hs.retentionLabel(retention)),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onAmberContainer,
                )
            }
        }
    }
}

@Composable
internal fun RouteHistoryEmptyCard(modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    val hs = currentHistoryStrings
    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = hs.emptyTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Text(text = hs.emptyMessage, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
        }
    }
}

@Composable
internal fun RouteHistoryEntryRow(
    entry: RouteHistoryEntry,
    isAlreadySaved: Boolean,
    today: LocalDate,
    onOpen: () -> Unit,
    onSaveToMyRoutes: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val hs = currentHistoryStrings
    val typo = MaterialTheme.typography
    val metaStyle = remember(typo) { typo.bodySmall.copy(fontFeatureSettings = "tnum") }
    val interaction = remember { MutableInteractionSource() }
    val usedDate = remember(entry.lastUsedEpochMs) {
        Instant.ofEpochMilli(entry.lastUsedEpochMs).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    val metaText = remember(entry.count, usedDate, today, s, hs) {
        "${hs.usedTimes(entry.count)} · ${s.relativeDate(usedDate, today)}"
    }

    LiquidCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .tactile(interaction, TactileSize.Card, NanarHaptic.Press)
                    .clip(nanarChipShape())
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = hs.openInPlanner,
                        onClick = onOpen,
                    )
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "${entry.from.shortName} → ${entry.to.shortName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metaText,
                    style = metaStyle,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val still = NanarDesign.reducedMotion || LocalNanarPowerState.current.isLowPowerEffective
            val designStyle = NanarDesign.designStyle
            AnimatedContent(
                targetState = isAlreadySaved,
                transitionSpec = {
                    if (still) fadeIn(snap()) togetherWith fadeOut(snap())
                    else (scaleIn(NanarSprings.bouncy(designStyle), initialScale = 0.65f) + fadeIn(NanarSprings.calm(designStyle))) togetherWith
                        (scaleOut(NanarSprings.snappyMicro(designStyle), targetScale = 0.72f) + fadeOut(NanarSprings.calm(designStyle)))
                },
                label = "historySavedIcon",
            ) { saved ->
                if (saved) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = hs.inMyRoutes,
                        tint = c.textTertiary,
                        modifier = Modifier.padding(horizontal = 8.dp).size(18.dp),
                    )
                } else {
                    LiquidIconButton(
                        icon = Icons.Rounded.BookmarkAdd,
                        contentDescription = hs.addToMyRoutes,
                        onClick = onSaveToMyRoutes,
                        tint = c.signal,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                }
            }
            LiquidIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = hs.removeFromHistory,
                onClick = onDelete,
                tint = c.textSecondary,
                size = 40.dp,
                iconSize = 20.dp,
            )
        }
    }
}
