package nl.nanartravel.app.ui.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarRadii
import nl.nanartravel.app.ui.design.Squircle
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.liquid.rememberLiquidPressState
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile

/**
 * Floating bottom interaction dock (`Dock` glass material) that morphs between its full card and a
 * compact pill on [NanarSprings.fluidMorph] and reports its root bounds via [onBoundsChanged] so
 * sheets (time, options, station picker) can grow directly out of the dock.
 */
@Composable
fun LiquidDock(
    collapsed: Boolean,
    onExpand: () -> Unit,
    liquidState: LiquidState?,
    modifier: Modifier = Modifier,
    onBoundsChanged: (Rect) -> Unit = {},
    compactContent: @Composable BoxScope.() -> Unit,
    expandedContent: @Composable BoxScope.() -> Unit,
) {
    val colors = NanarDesign.colors
    val ls = currentLiquidStrings
    val corner by animateDpAsState(
        targetValue = if (collapsed) 32.dp else NanarRadii.Sheet,
        animationSpec = NanarSprings.fluidMorph(),
        label = "dockCorner",
    )
    val dockShape = remember(corner, collapsed) {
        if (collapsed) Capsule else Squircle(corner)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = rememberLiquidPressState()

    val baseMod = modifier
        .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
        .animateContentSize(NanarSprings.fluidMorph())
        .then(if (collapsed) Modifier.wrapContentWidth() else Modifier.fillMaxWidth())
        .then(
            if (collapsed) {
                Modifier.tactile(interactionSource, TactileSize.Control, liquidPress = pressState)
            } else {
                Modifier
            },
        )
        .liquid(liquidState) {
            material(LiquidMaterial.Dock)
            shape = dockShape
            tint = colors.dockTint
            fallbackTint = colors.dockTint.copy(alpha = 0.94f)
            press = if (collapsed) pressState else null
        }
        .clip(dockShape)
        .then(
            if (collapsed) {
                Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = ls.dockExpand }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onExpand,
                    )
            } else {
                Modifier
            },
        )

    Box(modifier = baseMod, contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = collapsed,
            transitionSpec = { fadeIn(NanarSprings.calm()) togetherWith fadeOut(NanarSprings.calm()) },
            label = "dockMorphContent",
        ) { isCompact ->
            if (isCompact) {
                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp), content = compactContent)
            } else {
                Box(modifier = Modifier.fillMaxWidth().padding(14.dp), content = expandedContent)
            }
        }
    }
}
