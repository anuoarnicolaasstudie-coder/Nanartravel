package nl.nanartravel.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.LocalNanarGlassPalette
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.blurredCardBorder
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.design.resolveGlassPalette
import nl.nanartravel.app.ui.i18n.currentThemeStrings
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.motion.tactile

@Composable
fun GlassThemePill(
    style: GlassThemeStyle,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPalette = LocalNanarGlassPalette.current
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val colors = NanarDesign.colors
    val isDark = currentPalette.isDark
    val targetPalette = remember(style, isDark) { resolveGlassPalette(style, isDark) }
    val strings = currentThemeStrings
    val interactionSource = remember { MutableInteractionSource() }
    val still = shouldSnapMotion()
    val selectedProgress by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = NanarSprings.calm(designStyle, still),
        label = "themePillSelected",
    )
    val fillColor by animateColorAsState(
        targetValue = if (isSelected) currentPalette.glassPillActiveFill else currentPalette.surfaceFill,
        animationSpec = NanarSprings.calm(designStyle, still),
        label = "themePillFill",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 1.5.dp else 0.75.dp,
        animationSpec = NanarSprings.fluidMorph(designStyle, still),
        label = "themePillBorderWidth",
    )
    val labelColor by animateColorAsState(
        targetValue = if (isSelected) currentPalette.textPrimary else currentPalette.textSecondary,
        animationSpec = NanarSprings.calm(designStyle, still),
        label = "themePillLabel",
    )

    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .drawWithCache {
                val outline = CircleShape.createOutline(size, layoutDirection, this)
                val unselectedRim = Brush.linearGradient(currentPalette.borderGradient)
                val unselectedStroke = Stroke(width = 0.75.dp.toPx())
                onDrawBehind {
                    drawOutline(outline, fillColor)
                    val p = selectedProgress
                    if (p < 0.999f) {
                        if (isBlurred) {
                            drawOutline(outline, colors.blurredCardBorder, alpha = 1f - p, style = unselectedStroke)
                        } else {
                            drawOutline(outline, unselectedRim, alpha = 1f - p, style = unselectedStroke)
                        }
                    }
                    if (p > 0.001f) {
                        drawOutline(
                            outline = outline,
                            color = currentPalette.uiAccent,
                            alpha = p,
                            style = Stroke(width = borderWidth.toPx()),
                        )
                    }
                }
            }
            .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.RadioButton, onClick = onClick)
            .height(40.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((-4).dp), verticalAlignment = Alignment.CenterVertically) {
                val dotBorderColor = currentPalette.textPrimary.copy(alpha = if (isDark) 0.26f else 0.16f)
                targetPalette.previewDots.forEach { dotColor ->
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(dotColor, CircleShape)
                            .border(1.dp, dotBorderColor, CircleShape),
                    )
                }
            }
            Text(
                text = strings.themeName(style),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = labelColor,
            )
        }
        AnimatedVisibility(
            visible = isSelected,
            enter = fadeIn(NanarSprings.calm(designStyle, still)) +
                scaleIn(NanarSprings.iconPop(designStyle, still), initialScale = if (isBlurred) 0.7f else 0.4f) +
                expandHorizontally(NanarSprings.fluidMorph(designStyle, still), expandFrom = Alignment.Start),
            exit = fadeOut(NanarSprings.calm(designStyle, still)) +
                scaleOut(NanarSprings.fluidMorph(designStyle, still), targetScale = if (isBlurred) 0.7f else 0.4f) +
                shrinkHorizontally(NanarSprings.fluidMorph(designStyle, still), shrinkTowards = Alignment.Start),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = currentPalette.uiAccent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
