package nl.nanartravel.app.ui.liquid

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The traveller's taste in glass (Settings): clearer shows more of what is behind and bends it harder, frosted reads
 * more calmly. It scales every liquid tint, the frost and the optics; the opaque fallbacks ("Minder effecten", battery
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
