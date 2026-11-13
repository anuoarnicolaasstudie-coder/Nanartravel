package nl.nanartravel.app.data.repository

import android.content.Context
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.ui.i18n.AppLanguage

enum class ThemeMode(val labelNl: String, val labelEn: String = labelNl) {
    SYSTEM("Systeem", "System"),
    LIGHT("Licht", "Light"),
    DARK("Donker (AMOLED)", "Dark (AMOLED)"),
}

/** Persistent preferences for language, theme, notification master toggles, and commute defaults. */
class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("nanartravel_settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "") }.getOrDefault(ThemeMode.SYSTEM),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _language = MutableStateFlow(
        runCatching { AppLanguage.valueOf(prefs.getString(KEY_LANGUAGE, null) ?: "") }.getOrDefault(deviceLanguage()),
    )
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _platformChangeAlertsEnabled = MutableStateFlow(prefs.getBoolean(KEY_PLATFORM_ALERTS, true))
    val platformChangeAlertsEnabled: StateFlow<Boolean> = _platformChangeAlertsEnabled.asStateFlow()

    private val _departureRemindersEnabled = MutableStateFlow(prefs.getBoolean(KEY_DEPARTURE_REMINDERS, true))
    val departureRemindersEnabled: StateFlow<Boolean> = _departureRemindersEnabled.asStateFlow()

    private val _disruptionWarningsEnabled = MutableStateFlow(prefs.getBoolean(KEY_DISRUPTION_WARNINGS, true))
    val disruptionWarningsEnabled: StateFlow<Boolean> = _disruptionWarningsEnabled.asStateFlow()

    private val _defaultWalkingSpeed = MutableStateFlow(
        runCatching { WalkingSpeed.valueOf(prefs.getString(KEY_WALKING_SPEED, null) ?: "") }
            .getOrDefault(WalkingSpeed.NORMAL),
    )
    val defaultWalkingSpeed: StateFlow<WalkingSpeed> = _defaultWalkingSpeed.asStateFlow()

    private val _lowPowerCommuteMode = MutableStateFlow(prefs.getBoolean(KEY_LOW_POWER_COMMUTE, false))
    val lowPowerCommuteMode: StateFlow<Boolean> = _lowPowerCommuteMode.asStateFlow()

    /** How clear or frosted the app's glass is, by name of [nl.nanartravel.app.ui.liquid.GlassIntensity]. */
    private val _glassIntensity = MutableStateFlow(prefs.getString(KEY_GLASS_INTENSITY, null) ?: "BALANCED")
    val glassIntensity: StateFlow<String> = _glassIntensity.asStateFlow()

    /** The Planner opens with the GPS position as the origin, when the app may read it. */
    private val _startAtCurrentLocation = MutableStateFlow(prefs.getBoolean(KEY_START_AT_LOCATION, true))
    val startAtCurrentLocation: StateFlow<Boolean> = _startAtCurrentLocation.asStateFlow()

    fun setStartAtCurrentLocation(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_START_AT_LOCATION, enabled).apply()
        _startAtCurrentLocation.value = enabled
    }

    /** The location permission is asked for once at the first start, and never again by itself. */
    var locationPromptShown: Boolean
        get() = prefs.getBoolean(KEY_LOCATION_PROMPT_SHOWN, false)
        set(value) = prefs.edit().putBoolean(KEY_LOCATION_PROMPT_SHOWN, value).apply()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.name).apply()
        _language.value = language
    }

    fun setPlatformChangeAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLATFORM_ALERTS, enabled).apply()
        _platformChangeAlertsEnabled.value = enabled
    }

    fun setDepartureRemindersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEPARTURE_REMINDERS, enabled).apply()
        _departureRemindersEnabled.value = enabled
    }

    fun setDisruptionWarningsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DISRUPTION_WARNINGS, enabled).apply()
        _disruptionWarningsEnabled.value = enabled
    }

    fun setDefaultWalkingSpeed(speed: WalkingSpeed) {
        prefs.edit().putString(KEY_WALKING_SPEED, speed.name).apply()
        _defaultWalkingSpeed.value = speed
    }

    fun setGlassIntensity(name: String) {
        prefs.edit().putString(KEY_GLASS_INTENSITY, name).apply()
        _glassIntensity.value = name
    }

    fun setLowPowerCommuteMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOW_POWER_COMMUTE, enabled).apply()
        _lowPowerCommuteMode.value = enabled
    }

    /** The last search as written by [nl.nanartravel.app.data.local.JourneyCodec], or null for none. */
    val lastFromStationJson: String? get() = prefs.getString(KEY_LAST_FROM, null)
    val lastToStationJson: String? get() = prefs.getString(KEY_LAST_TO, null)

    fun setLastSearch(fromJson: String?, toJson: String?) {
        prefs.edit().apply {
            fromJson?.let { putString(KEY_LAST_FROM, it) }
            toJson?.let { putString(KEY_LAST_TO, it) }
        }.apply()
    }

    /**
     * The board last opened on Departures (a [nl.nanartravel.app.data.local.JourneyCodec] station), or null.
     * Departures opens on it again, and the Departures widget shows it. Never the GPS position.
     */
    private val _boardStationJson = MutableStateFlow(prefs.getString(KEY_BOARD_STATION, null))
    val boardStationJson: StateFlow<String?> = _boardStationJson.asStateFlow()

    fun setBoardStation(json: String) {
        if (json == _boardStationJson.value) return
        prefs.edit().putString(KEY_BOARD_STATION, json).apply()
        _boardStationJson.value = json
    }

    /** Platform changes already announced, so a restart does not announce them again. */
    fun notifiedAlertKeys(): List<String> =
        prefs.getString(KEY_NOTIFIED_ALERTS, null)?.split(ALERT_KEY_SEPARATOR).orEmpty()

    fun setNotifiedAlertKeys(keys: List<String>) {
        prefs.edit().putString(KEY_NOTIFIED_ALERTS, keys.joinToString(ALERT_KEY_SEPARATOR)).apply()
    }

    private fun deviceLanguage(): AppLanguage =
        if (Locale.getDefault().language == "nl") AppLanguage.NL else AppLanguage.EN

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_LANGUAGE = "app_language"
        const val KEY_PLATFORM_ALERTS = "master_platform_alerts"
        const val KEY_DEPARTURE_REMINDERS = "master_departure_reminders"
        const val KEY_DISRUPTION_WARNINGS = "master_disruption_warnings"
        const val KEY_WALKING_SPEED = "default_walking_speed"
        const val KEY_LOW_POWER_COMMUTE = "low_power_commute_mode"
        const val KEY_GLASS_INTENSITY = "glass_intensity"
        const val KEY_START_AT_LOCATION = "start_at_current_location"
        const val KEY_LOCATION_PROMPT_SHOWN = "location_prompt_shown"
        const val KEY_LAST_FROM = "last_from_station"
        const val KEY_LAST_TO = "last_to_station"
        const val KEY_NOTIFIED_ALERTS = "notified_alert_keys"
        const val KEY_BOARD_STATION = "board_station"
        const val ALERT_KEY_SEPARATOR = "\n"
    }
}
