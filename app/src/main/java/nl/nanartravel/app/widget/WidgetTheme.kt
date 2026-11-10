package nl.nanartravel.app.widget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.widget.RemoteViews
import nl.nanartravel.app.R
import nl.nanartravel.app.data.repository.ThemeMode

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
    0xFFFFFFFF.toInt(), 0xFFA8A8B3.toInt(), 0xFF8E8E99.toInt(), 0xFF3E8BFF.toInt(),
    0xFFFFB300.toInt(), 0xFFFF4D4D.toInt(), 0xFF3DDC84.toInt(), 0xFF3A3A42.toInt(),
    R.drawable.widget_bg_dark, R.drawable.widget_chip_dark,
)

val LightWidgetPalette = WidgetPalette(
    0xFF0B0B0F.toInt(), 0xFF63636E.toInt(), 0xFF696974.toInt(), 0xFF0A6CFF.toInt(),
    0xFF975800.toInt(), 0xFFD92D2D.toInt(), 0xFF0B773A.toInt(), 0xFFE3E3EA.toInt(),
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
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                views.setColorInt(id, method, pick(LightWidgetPalette), pick(DarkWidgetPalette))
            else -> views.setInt(id, method, pick(now))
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
        fun of(context: Context, mode: ThemeMode): WidgetTheme {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
            val now = if (night) DarkWidgetPalette else LightWidgetPalette
            val forced = when (mode) {
                ThemeMode.SYSTEM -> null
                ThemeMode.DARK -> DarkWidgetPalette
                ThemeMode.LIGHT -> LightWidgetPalette
            }
            return WidgetTheme(forced, now)
        }
    }
}
