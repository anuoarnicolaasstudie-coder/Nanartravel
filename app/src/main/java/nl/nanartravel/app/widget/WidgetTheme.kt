package nl.nanartravel.app.widget

import android.content.Context
import android.content.res.Configuration
import android.widget.RemoteViews
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.R

/** The app's `Nanar.colors` that a widget uses, with the card and capsule drawn in that theme. */
data class WidgetPalette(
    val primary: Int,
    val secondary: Int,
    val tertiary: Int,
    val accent: Int,
    val amber: Int,
    val red: Int,
    val green: Int,
    /** An opaque capsule for a walk, where a line badge has its line's colour. */
    val walkPill: Int,
    val card: Int,
    val chip: Int,
)

val DarkWidgetPalette = WidgetPalette(
    0xFFFFFFFF.toInt(), 0xFFB4B4BC.toInt(), 0xFF9A9AA2.toInt(), 0xFF5AA9FF.toInt(),
    0xFFFFB547.toInt(), 0xFFFF6B61.toInt(), 0xFF34D399.toInt(), 0xFF2C2C33.toInt(),
    R.drawable.widget_bg_dark, R.drawable.widget_chip_dark,
)

val LightWidgetPalette = WidgetPalette(
    0xFF0A0A0C.toInt(), 0xFF45454D.toInt(), 0xFF5A5A63.toInt(), 0xFF0055C8.toInt(),
    0xFF845000.toInt(), 0xFFB21E29.toInt(), 0xFF066A36.toInt(), 0xFFE2E3E8.toInt(),
    R.drawable.widget_bg_light, R.drawable.widget_chip_light,
)

/**
 * The app's theme setting on a widget. A forced theme uses its own colours. "System" follows the phone, also when
 * it switches later: from Android 12 both colours go along and the launcher picks, before that the layouts' own
 * `values-night` colours do it and only status colours are set for the theme of the moment.
 */
class WidgetTheme private constructor(private val forced: WidgetPalette?, private val now: WidgetPalette) {
    private fun color(views: RemoteViews, id: Int, method: String, pick: (WidgetPalette) -> Int) {
        when {
            forced != null -> views.setInt(id, method, pick(forced))
            else -> views.setColorInt(id, method, pick(LightWidgetPalette), pick(DarkWidgetPalette))
        }
    }

    fun text(views: RemoteViews, id: Int, pick: (WidgetPalette) -> Int) = color(views, id, "setTextColor", pick)

    fun tint(views: RemoteViews, id: Int, pick: (WidgetPalette) -> Int) = color(views, id, "setColorFilter", pick)

    /** The card, and the tonal capsules on it, only need setting when the theme is not the phone's. */
    fun card(views: RemoteViews, id: Int = android.R.id.background) {
        forced?.let { views.setInt(id, "setBackgroundResource", it.card) }
    }

    fun chip(views: RemoteViews, id: Int) {
        forced?.let { views.setInt(id, "setBackgroundResource", it.chip) }
    }

    companion object {
        fun of(context: Context, mode: AppearanceMode): WidgetTheme {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
            val now = if (night) DarkWidgetPalette else LightWidgetPalette
            val forced = when (mode) {
                AppearanceMode.SYSTEM -> null
                AppearanceMode.DARK_AMOLED -> DarkWidgetPalette
                AppearanceMode.LIGHT -> LightWidgetPalette
            }
            return WidgetTheme(forced, now)
        }
    }
}
