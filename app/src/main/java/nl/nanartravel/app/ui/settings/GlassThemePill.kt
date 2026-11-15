package nl.nanartravel.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.LocalNanarGlassPalette
import nl.nanartravel.app.ui.design.liquidGlassCard
import nl.nanartravel.app.ui.design.resolveGlassPalette
import nl.nanartravel.app.ui.i18n.currentThemeStrings
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile

@Composable
fun GlassThemePill(
    style: GlassThemeStyle,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPalette = LocalNanarGlassPalette.current
    val isDark = currentPalette.isDark
    val targetPalette = remember(style, isDark) { resolveGlassPalette(style, isDark) }
    val strings = currentThemeStrings
    val interactionSource = remember { MutableInteractionSource() }

    val pillModifier = if (isSelected) {
        Modifier
            .clip(CircleShape)
            .background(currentPalette.glassPillActiveFill, CircleShape)
            .border(1.5.dp, currentPalette.uiAccent, CircleShape)
    } else {
        Modifier.liquidGlassCard(shape = CircleShape, borderWidth = 0.75.dp)
    }

    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(pillModifier)
            .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.RadioButton, onClick = onClick)
            .height(40.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-4).dp), verticalAlignment = Alignment.CenterVertically) {
            targetPalette.previewDots.forEach { dotColor ->
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(dotColor, CircleShape)
                        .border(1.dp, currentPalette.hairline, CircleShape),
                )
            }
        }
        Text(
            text = strings.themeName(style),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) currentPalette.textPrimary else currentPalette.textSecondary,
        )
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = currentPalette.uiAccent,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
