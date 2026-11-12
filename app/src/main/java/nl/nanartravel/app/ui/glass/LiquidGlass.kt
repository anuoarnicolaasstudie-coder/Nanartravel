package nl.nanartravel.app.ui.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import nl.nanartravel.app.ui.theme.NanarColors

/**
 * The app's liquid glass: a soft shadow, the blurred backdrop with a little extra colour, the rim lens for [depth]s
 * that have one, a tint, and an edge that catches the shared light. Without blur (previews, "Minder effecten",
 * battery saver) the opaque [fallbackTint] takes the blur's place.
 */
fun Modifier.liquidGlass(
    colors: NanarColors,
    backdrop: BackdropState,
    shape: Shape,
    depth: GlassDepth,
    tint: Color = if (depth == GlassDepth.Dock) colors.dockGlass else colors.glassTint,
    fallbackTint: Color = if (depth == GlassDepth.Dock) colors.sheetSolid else colors.glassFallback,
    alpha: () -> Float = { 1f },
): Modifier = glassSurface(
    colors, backdrop, shape, tint, fallbackTint, alpha,
    lens = depth.lens, blurRadius = depth.blur, lensRim = depth.rim, lensBend = depth.bend,
)
