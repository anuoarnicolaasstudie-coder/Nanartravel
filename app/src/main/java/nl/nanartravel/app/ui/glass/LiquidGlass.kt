package nl.nanartravel.app.ui.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import nl.nanartravel.app.ui.theme.NanarColors

/**
 * How deep a pane of glass is, which decides what it does. Floating glass that the backdrop shows through gets a real
 * blur; the two that carry the most important controls also get the rim lens. Cards in a list get no live blur (a
 * blurred layer per card would cost too much): their translucent fill and the light on their edge read as glass.
 */
enum class GlassDepth(val lens: Boolean) {
    /** The navigation bar: floats over everything. */
    Chrome(lens = true),

    /** The search dock and the station bar: text and controls on them, so a heavier tint. */
    Dock(lens = true),

    /** Floating panels: the alert banner, the add button. */
    Panel(lens = false),
}

/**
 * The app's liquid glass: a soft shadow, the blurred backdrop with a little extra colour, the rim lens for [depth]s
 * that have one (Android 13+), a tint, and an edge that catches the shared light. Without blur (below Android 12L,
 * previews, "Minder effecten", battery saver) the opaque [fallbackTint] takes the blur's place.
 */
fun Modifier.liquidGlass(
    colors: NanarColors,
    backdrop: BackdropState,
    shape: Shape,
    depth: GlassDepth,
    tint: Color = if (depth == GlassDepth.Dock) colors.dockGlass else colors.glassTint,
    fallbackTint: Color = if (depth == GlassDepth.Dock) colors.sheetSolid else colors.glassFallback,
    alpha: () -> Float = { 1f },
): Modifier = glassSurface(colors, backdrop, shape, tint, fallbackTint, alpha, lens = depth.lens)
