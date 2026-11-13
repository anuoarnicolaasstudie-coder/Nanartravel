package nl.nanartravel.app.ui.glass

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How deep a pane of glass is, which decides everything it does: the only place glass numbers live, as springs live
 * in NanarSprings. The parameters follow the liquid-glass model ([GlassShaders]):
 * - [blur] the frost: lighter frost shows more of what is behind, bent;
 * - [refraction] the face's lens power (0.04 to 0.12), [rim] and [bend] the curved edge;
 * - [dispersion] the colour split at the bend, as a share of it; [edge] the rim lit from within;
 * - [saturation] how much colour the backdrop keeps (1 neutral, 1.2 to 1.4 vivid).
 * Cards in a list are not a depth: a live blur per card would cost too much, their translucent fill and lit edge do.
 * Starting points tuned against the reference guide's ranges; check them on the S25 Ultra.
 */
enum class GlassDepth(
    val lens: Boolean,
    val blur: Dp,
    val rim: Dp,
    val bend: Dp,
    val refraction: Float,
    val dispersion: Float,
    val edge: Float,
    val saturation: Float,
) {
    /** The navigation bar: floats over everything, light frost so the list shows through it, bent. */
    Chrome(true, blur = 16.dp, rim = 16.dp, bend = 7.dp, refraction = 0.08f, dispersion = 0.3f, edge = 0.10f, saturation = 1.4f),

    /** The search dock, the station bar, a sheet's footer: text and controls on them, so more frost and less bend. */
    Dock(true, blur = 24.dp, rim = 16.dp, bend = 6.dp, refraction = 0.04f, dispersion = 0.2f, edge = 0.08f, saturation = 1.3f),

    /** Floating panels: the alert banner, the add button. */
    Panel(true, blur = 20.dp, rim = 12.dp, bend = 5.dp, refraction = 0.06f, dispersion = 0.25f, edge = 0.10f, saturation = 1.35f),

    /** Sheets: they reuse the blur already made of the app behind (lifted there), so no frost or colour of their own. */
    Sheet(true, blur = 0.dp, rim = 20.dp, bend = 8.dp, refraction = 0.025f, dispersion = 0.25f, edge = 0.08f, saturation = 1f),

    /** Small controls on glass: icon buttons, capsules. Little frost and the strongest lens for their size. */
    Control(true, blur = 12.dp, rim = 10.dp, bend = 4.dp, refraction = 0.12f, dispersion = 0.35f, edge = 0.14f, saturation = 1.4f),
}

/**
 * The traveller's taste in glass (Settings): clearer shows more of what is behind and bends it harder, frosted reads
 * more calmly. It scales every glass tint, the frost and the optics; the opaque fallbacks ("Minder effecten", battery
 * saver) never change.
 */
enum class GlassIntensity(val tintScale: Float, val bendScale: Float, val frostScale: Float) {
    CLEAR(tintScale = 0.72f, bendScale = 1.3f, frostScale = 0.6f),
    BALANCED(tintScale = 1f, bendScale = 1f, frostScale = 1f),
    FROSTED(tintScale = 1.25f, bendScale = 0.75f, frostScale = 1.4f),
}

val LocalGlassIntensity = staticCompositionLocalOf { GlassIntensity.BALANCED }

/** A glass tint at the traveller's [intensity]. Never fully opaque: glass that hides its backdrop is not glass. */
fun Color.atIntensity(intensity: GlassIntensity): Color =
    if (intensity == GlassIntensity.BALANCED) this else copy(alpha = (alpha * intensity.tintScale).coerceIn(0f, 0.97f))
