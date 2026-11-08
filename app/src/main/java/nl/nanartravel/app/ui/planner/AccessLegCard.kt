package nl.nanartravel.app.ui.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.ui.components.ChipShape
import nl.nanartravel.app.ui.components.IconDisc
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.components.modeIcon
import nl.nanartravel.app.ui.components.oneUiBouncyClickable
import nl.nanartravel.app.ui.i18n.accessLegText
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.map.NavigateInMapsPill
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.util.hhmm

/** The first or last stretch in the timeline: "± 6 min (400m) lopen · Route ›", with navigation. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccessLegCard(
    leg: JourneyLeg,
    onShowRoute: () -> Unit,
    modifier: Modifier = Modifier,
    ovFietsBikes: Int? = null,
) {
    val c = Nanar.colors
    val s = currentStrings
    val target = leg.to.location
    val title = if (leg.accessRole == AccessRole.FIRST_MILE || leg.to.isTransitStop) {
        s.toPlace(leg.to.name)
    } else {
        s.toYourDestination
    }

    SquircleCard(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconDisc(icon = modeIcon(leg.mode), tint = c.accent, container = c.accentContainer)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Text(
                    text = "${leg.actualDeparture.hhmm()} → ${leg.actualArrival.hhmm()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = buildString {
                            append("± ")
                            append(s.accessLegText(leg))
                            if (ovFietsBikes != null) {
                                append(" · ")
                                append(s.ovFietsStock(ovFietsBikes))
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                    )
                    Row(
                        modifier = Modifier
                            .oneUiBouncyClickable(onShowRoute, ChipShape, onClickLabel = s.showRouteOnMap)
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = s.showRoute,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = c.accent,
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        if (target != null) {
            NavigateInMapsPill(
                target = target,
                mode = leg.mode,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            )
        }
    }
}
