package nl.nanartravel.app.ui.glass

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How deep a pane of glass is, which decides everything it does: how much it blurs, and how wide and how strong the
 * rim lens that bends the backdrop at its edge is. The only place glass numbers live, as springs live in NanarSprings.
 * Cards in a list are not a depth: a live blur per card would cost too much, their translucent fill and lit edge do.
 * The numbers are starting points tuned on the S25 Ultra; no maker publishes theirs.
 */
enum class GlassDepth(val lens: Boolean, val blur: Dp, val rim: Dp, val bend: Dp) {
    /** The navigation bar: floats over everything. */
    Chrome(lens = true, blur = 28.dp, rim = 16.dp, bend = 7.dp),

    /** The search dock, the station bar, a sheet's footer: text and controls on them, so a heavier tint. */
    Dock(lens = true, blur = 28.dp, rim = 16.dp, bend = 7.dp),

    /** Floating panels: the alert banner, the add button. */
    Panel(lens = true, blur = 28.dp, rim = 12.dp, bend = 5.dp),

    /** Sheets: they reuse the blur already made of the app behind, so [blur] is the extra they add (none). */
    Sheet(lens = true, blur = 0.dp, rim = 20.dp, bend = 8.dp),

    /** Small controls on glass: icon buttons, pills. The strongest bend for their size. */
    Control(lens = true, blur = 20.dp, rim = 10.dp, bend = 4.dp),
}

/**
 * The traveller's taste in glass (Settings): clearer shows more of what is behind, frosted reads more calmly. It scales
 * every glass tint and the rim lens; the opaque fallbacks ("Minder effecten", battery saver) never change.
 */
enum class GlassIntensity(val tintScale: Float, val bendScale: Float) {
    CLEAR(tintScale = 0.72f, bendScale = 1.3f),
    BALANCED(tintScale = 1f, bendScale = 1f),
    FROSTED(tintScale = 1.25f, bendScale = 0.75f),
}

val LocalGlassIntensity = staticCompositionLocalOf { GlassIntensity.BALANCED }

/** A glass tint at the traveller's [intensity]. Never fully opaque: glass that hides its backdrop is not glass. */
fun Color.atIntensity(intensity: GlassIntensity): Color =
    if (intensity == GlassIntensity.BALANCED) this else copy(alpha = (alpha * intensity.tintScale).coerceIn(0f, 0.97f))
