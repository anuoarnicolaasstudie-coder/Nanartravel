package nl.nanartravel.app.widget

import android.content.Context
import android.content.SharedPreferences
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.design.GlassThemeStyle

/** Transport mode filter for [DeparturesWidget] instances. */
enum class BoardModeFilter {
    ALL,
    TRAIN_ONLY,
    LOCAL_TRANSIT,
    ;

    fun matches(mode: TransitMode): Boolean = when (this) {
        ALL -> true
        TRAIN_ONLY -> mode == TransitMode.INTERCITY || mode == TransitMode.SPRINTER
        LOCAL_TRANSIT -> mode == TransitMode.BUS || mode == TransitMode.TRAM || mode == TransitMode.METRO
    }
}

/** Per-instance configuration for a placed [nl.nanartravel.app.alerts.NextTripWidget]. */
data class TripWidgetConfig(
    val savedRouteId: Long? = null,
    val reversed: Boolean = false,
    val showLeaveAt: Boolean = true,
    val appearanceOverride: AppearanceMode? = null,
    val glassStyleOverride: GlassThemeStyle? = null,
    val useBlurGlass: Boolean = true,
    val opacityPercent: Int = DEFAULT_OPACITY_PERCENT,
)

/** Per-instance configuration for a placed [DeparturesWidget]. */
data class BoardWidgetConfig(
    val stationJson: String? = null,
    val modeFilter: BoardModeFilter = BoardModeFilter.ALL,
    val appearanceOverride: AppearanceMode? = null,
    val glassStyleOverride: GlassThemeStyle? = null,
    val useBlurGlass: Boolean = true,
    val opacityPercent: Int = DEFAULT_OPACITY_PERCENT,
)

internal const val DEFAULT_OPACITY_PERCENT = 62
internal const val MIN_BLUR_OPACITY_PERCENT = 15
internal const val MAX_BLUR_OPACITY_PERCENT = 95
private const val SOLID_ALPHA = 245

/**
 * Resolves the background alpha (`0..255`) for `@android:id/background`.
 *
 * One UI Home only enables native wallpaper blur when the background alpha is strictly in `1..254`.
 */
internal fun resolvedBackgroundAlpha(useBlurGlass: Boolean, opacityPercent: Int): Int =
    if (useBlurGlass) {
        val clamped = opacityPercent.coerceIn(MIN_BLUR_OPACITY_PERCENT, MAX_BLUR_OPACITY_PERCENT)
        ((clamped * 255) / 100).coerceIn(1, 254)
    } else {
        SOLID_ALPHA
    }

internal fun effectiveRouteLabel(route: SavedRoute, reversed: Boolean): String =
    if (reversed) "${route.to.shortName} → ${route.from.shortName}" else route.label

internal fun effectiveEndpoints(route: SavedRoute, reversed: Boolean): Pair<Station, Station> =
    if (reversed) route.to to route.from else route.from to route.to

/**
 * Per-`appWidgetId` [SharedPreferences] store for widget content and One UI glass appearance overrides.
 */
class WidgetPreferences internal constructor(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    fun tripConfig(appWidgetId: Int): TripWidgetConfig {
        val prefix = keyPrefix(appWidgetId)
        val savedRouteId = if (prefs.contains(prefix + KEY_ROUTE_ID)) {
            prefs.getLong(prefix + KEY_ROUTE_ID, -1L).takeIf { it >= 0L }
        } else {
            null
        }
        return TripWidgetConfig(
            savedRouteId = savedRouteId,
            reversed = prefs.getBoolean(prefix + KEY_REVERSED, false),
            showLeaveAt = prefs.getBoolean(prefix + KEY_SHOW_LEAVE_AT, true),
            appearanceOverride = parseEnum<AppearanceMode>(prefs.getString(prefix + KEY_APPEARANCE, null)),
            glassStyleOverride = parseEnum<GlassThemeStyle>(prefs.getString(prefix + KEY_GLASS_STYLE, null)),
            useBlurGlass = prefs.getBoolean(prefix + KEY_USE_BLUR, true),
            opacityPercent = prefs.getInt(prefix + KEY_OPACITY, DEFAULT_OPACITY_PERCENT),
        )
    }

    fun saveTripConfig(appWidgetId: Int, config: TripWidgetConfig) {
        val prefix = keyPrefix(appWidgetId)
        prefs.edit().apply {
            if (config.savedRouteId != null) {
                putLong(prefix + KEY_ROUTE_ID, config.savedRouteId)
            } else {
                remove(prefix + KEY_ROUTE_ID)
            }
            putBoolean(prefix + KEY_REVERSED, config.reversed)
            putBoolean(prefix + KEY_SHOW_LEAVE_AT, config.showLeaveAt)
            putAppearance(this, prefix, config.appearanceOverride, config.glassStyleOverride, config.useBlurGlass, config.opacityPercent)
        }.apply()
    }

    /** Flips the persisted direction for [appWidgetId] and returns the new `reversed` state. */
    fun toggleTripReversed(appWidgetId: Int): Boolean {
        val current = tripConfig(appWidgetId)
        val next = !current.reversed
        saveTripConfig(appWidgetId, current.copy(reversed = next))
        return next
    }

    fun boardConfig(appWidgetId: Int): BoardWidgetConfig {
        val prefix = keyPrefix(appWidgetId)
        return BoardWidgetConfig(
            stationJson = prefs.getString(prefix + KEY_STATION_JSON, null)?.takeIf { it.isNotBlank() },
            modeFilter = parseEnum<BoardModeFilter>(prefs.getString(prefix + KEY_MODE_FILTER, null))
                ?: BoardModeFilter.ALL,
            appearanceOverride = parseEnum<AppearanceMode>(prefs.getString(prefix + KEY_APPEARANCE, null)),
            glassStyleOverride = parseEnum<GlassThemeStyle>(prefs.getString(prefix + KEY_GLASS_STYLE, null)),
            useBlurGlass = prefs.getBoolean(prefix + KEY_USE_BLUR, true),
            opacityPercent = prefs.getInt(prefix + KEY_OPACITY, DEFAULT_OPACITY_PERCENT),
        )
    }

    fun saveBoardConfig(appWidgetId: Int, config: BoardWidgetConfig) {
        val prefix = keyPrefix(appWidgetId)
        prefs.edit().apply {
            if (!config.stationJson.isNullOrBlank()) {
                putString(prefix + KEY_STATION_JSON, config.stationJson)
            } else {
                remove(prefix + KEY_STATION_JSON)
            }
            putString(prefix + KEY_MODE_FILTER, config.modeFilter.name)
            putAppearance(this, prefix, config.appearanceOverride, config.glassStyleOverride, config.useBlurGlass, config.opacityPercent)
        }.apply()
    }

    fun remove(appWidgetId: Int) {
        val prefix = keyPrefix(appWidgetId)
        prefs.edit()
            .remove(prefix + KEY_ROUTE_ID)
            .remove(prefix + KEY_REVERSED)
            .remove(prefix + KEY_SHOW_LEAVE_AT)
            .remove(prefix + KEY_STATION_JSON)
            .remove(prefix + KEY_MODE_FILTER)
            .remove(prefix + KEY_APPEARANCE)
            .remove(prefix + KEY_GLASS_STYLE)
            .remove(prefix + KEY_USE_BLUR)
            .remove(prefix + KEY_OPACITY)
            .apply()
    }

    private fun putAppearance(
        editor: SharedPreferences.Editor,
        prefix: String,
        appearance: AppearanceMode?,
        glassStyle: GlassThemeStyle?,
        useBlurGlass: Boolean,
        opacityPercent: Int,
    ) {
        if (appearance != null) editor.putString(prefix + KEY_APPEARANCE, appearance.name)
        else editor.remove(prefix + KEY_APPEARANCE)
        if (glassStyle != null) editor.putString(prefix + KEY_GLASS_STYLE, glassStyle.name)
        else editor.remove(prefix + KEY_GLASS_STYLE)
        editor.putBoolean(prefix + KEY_USE_BLUR, useBlurGlass)
        editor.putInt(prefix + KEY_OPACITY, opacityPercent.coerceIn(MIN_BLUR_OPACITY_PERCENT, 100))
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?): T? =
        raw?.let { name -> enumValues<T>().firstOrNull { it.name == name } }

    private fun keyPrefix(appWidgetId: Int): String = "w_${appWidgetId}_"

    private companion object {
        const val PREFS_NAME = "nanartravel_widget_prefs"
        const val KEY_ROUTE_ID = "route_id"
        const val KEY_REVERSED = "reversed"
        const val KEY_SHOW_LEAVE_AT = "show_leave_at"
        const val KEY_STATION_JSON = "station_json"
        const val KEY_MODE_FILTER = "mode_filter"
        const val KEY_APPEARANCE = "appearance"
        const val KEY_GLASS_STYLE = "glass_style"
        const val KEY_USE_BLUR = "use_blur"
        const val KEY_OPACITY = "opacity"
    }
}
