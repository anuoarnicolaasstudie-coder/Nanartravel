package nl.nanartravel.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.i18n.AppLanguage

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "nanartravel_settings")

val PREF_KEY_APPEARANCE_MODE = stringPreferencesKey("appearance_mode")
val PREF_KEY_GLASS_THEME_STYLE = stringPreferencesKey("glass_theme_style")

enum class AppearanceMode(val labelNl: String, val labelEn: String = labelNl) {
    DARK_AMOLED("Donker (AMOLED)", "Dark (AMOLED)"),
    LIGHT("Licht", "Light"),
    SYSTEM("Systeem", "System"),
}

enum class ThemeMode(val labelNl: String, val labelEn: String = labelNl) {
    SYSTEM("Systeem", "System"),
    LIGHT("Licht", "Light"),
    DARK("Donker (AMOLED)", "Dark (AMOLED)"),
}

/** Persistent preferences for language, theme, notification master toggles, and commute defaults. */
class SettingsRepository(
    context: Context? = null,
    private val prefs: SharedPreferences = context?.getSharedPreferences("nanartravel_settings", Context.MODE_PRIVATE)
        ?: error("Context or SharedPreferences required"),
    private val dataStore: DataStore<Preferences> = context?.settingsDataStore
        ?: error("Context or DataStore required"),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {

    private val _appearanceMode = MutableStateFlow(
        prefs.getString(KEY_APPEARANCE, null)?.let { runCatching { AppearanceMode.valueOf(it) }.getOrNull() }
            ?: prefs.getString(KEY_THEME, null)?.let {
                when (runCatching { ThemeMode.valueOf(it) }.getOrNull()) {
                    ThemeMode.DARK -> AppearanceMode.DARK_AMOLED
                    ThemeMode.LIGHT -> AppearanceMode.LIGHT
                    ThemeMode.SYSTEM -> AppearanceMode.SYSTEM
                    null -> null
                }
            } ?: AppearanceMode.DARK_AMOLED,
    )
    val appearanceMode: StateFlow<AppearanceMode> = _appearanceMode.asStateFlow()

    private val _glassThemeStyle = MutableStateFlow(
        prefs.getString(KEY_GLASS_STYLE, null)?.let { runCatching { GlassThemeStyle.valueOf(it) }.getOrNull() }
            ?: GlassThemeStyle.OBSIDIAN,
    )
    val glassThemeStyle: StateFlow<GlassThemeStyle> = _glassThemeStyle.asStateFlow()

    private val _themeMode = MutableStateFlow(
        when (_appearanceMode.value) {
            AppearanceMode.DARK_AMOLED -> ThemeMode.DARK
            AppearanceMode.LIGHT -> ThemeMode.LIGHT
            AppearanceMode.SYSTEM -> ThemeMode.SYSTEM
        },
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    init {
        scope.launch {
            dataStore.data
                .map { it[PREF_KEY_APPEARANCE_MODE] }
                .distinctUntilChanged()
                .collect { raw ->
                    raw?.let {
                        runCatching { AppearanceMode.valueOf(it) }.getOrNull()?.let { mode ->
                            if (_appearanceMode.value != mode) {
                                _appearanceMode.value = mode
                                _themeMode.value = when (mode) {
                                    AppearanceMode.DARK_AMOLED -> ThemeMode.DARK
                                    AppearanceMode.LIGHT -> ThemeMode.LIGHT
                                    AppearanceMode.SYSTEM -> ThemeMode.SYSTEM
                                }
                            }
                        }
                    }
                }
        }
        scope.launch {
            dataStore.data
                .map { it[PREF_KEY_GLASS_THEME_STYLE] }
                .distinctUntilChanged()
                .collect { raw ->
                    raw?.let {
                        runCatching { GlassThemeStyle.valueOf(it) }.getOrNull()?.let { style ->
                            if (_glassThemeStyle.value != style) {
                                _glassThemeStyle.value = style
                            }
                        }
                    }
                }
        }
    }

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

    private val _alightingRemindersEnabled = MutableStateFlow(prefs.getBoolean(KEY_ALIGHTING_REMINDERS, true))
    val alightingRemindersEnabled: StateFlow<Boolean> = _alightingRemindersEnabled.asStateFlow()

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

    suspend fun setAppearanceMode(mode: AppearanceMode) {
        val tm = when (mode) {
            AppearanceMode.DARK_AMOLED -> ThemeMode.DARK
            AppearanceMode.LIGHT -> ThemeMode.LIGHT
            AppearanceMode.SYSTEM -> ThemeMode.SYSTEM
        }
        _appearanceMode.value = mode
        _themeMode.value = tm
        prefs.edit().putString(KEY_APPEARANCE, mode.name).putString(KEY_THEME, tm.name).apply()
        dataStore.edit { it[PREF_KEY_APPEARANCE_MODE] = mode.name }
    }

    fun setAppearanceModeAsync(mode: AppearanceMode) {
        val tm = when (mode) {
            AppearanceMode.DARK_AMOLED -> ThemeMode.DARK
            AppearanceMode.LIGHT -> ThemeMode.LIGHT
            AppearanceMode.SYSTEM -> ThemeMode.SYSTEM
        }
        _appearanceMode.value = mode
        _themeMode.value = tm
        prefs.edit().putString(KEY_APPEARANCE, mode.name).putString(KEY_THEME, tm.name).apply()
        scope.launch {
            dataStore.edit { it[PREF_KEY_APPEARANCE_MODE] = mode.name }
        }
    }

    suspend fun setGlassThemeStyle(style: GlassThemeStyle) {
        _glassThemeStyle.value = style
        prefs.edit().putString(KEY_GLASS_STYLE, style.name).apply()
        dataStore.edit { it[PREF_KEY_GLASS_THEME_STYLE] = style.name }
    }

    fun setGlassThemeStyleAsync(style: GlassThemeStyle) {
        _glassThemeStyle.value = style
        prefs.edit().putString(KEY_GLASS_STYLE, style.name).apply()
        scope.launch {
            dataStore.edit { it[PREF_KEY_GLASS_THEME_STYLE] = style.name }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        val appearance = when (mode) {
            ThemeMode.DARK -> AppearanceMode.DARK_AMOLED
            ThemeMode.LIGHT -> AppearanceMode.LIGHT
            ThemeMode.SYSTEM -> AppearanceMode.SYSTEM
        }
        setAppearanceModeAsync(appearance)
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

    fun setAlightingRemindersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALIGHTING_REMINDERS, enabled).apply()
        _alightingRemindersEnabled.value = enabled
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

    private val _alertsHintDismissed = MutableStateFlow(prefs.getBoolean(KEY_ALERTS_HINT_DISMISSED, false))
    val alertsHintDismissed: StateFlow<Boolean> = _alertsHintDismissed.asStateFlow()

    fun dismissAlertsHint() {
        prefs.edit().putBoolean(KEY_ALERTS_HINT_DISMISSED, true).apply()
        _alertsHintDismissed.value = true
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

    fun clearLastToStation() {
        prefs.edit().remove(KEY_LAST_TO).apply()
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

    val lastSeenUpdateVersionCode: Int
        get() = prefs.getInt(KEY_LAST_SEEN_UPDATE_VERSION, 0)

    fun markUpdateVersionSeen(versionCode: Int) {
        if (versionCode > lastSeenUpdateVersionCode) {
            prefs.edit().putInt(KEY_LAST_SEEN_UPDATE_VERSION, versionCode).apply()
        }
    }

    private fun deviceLanguage(): AppLanguage =
        if (Locale.getDefault().language == "nl") AppLanguage.NL else AppLanguage.EN

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_APPEARANCE = "appearance_mode"
        const val KEY_GLASS_STYLE = "glass_theme_style"
        const val KEY_LANGUAGE = "app_language"
        const val KEY_PLATFORM_ALERTS = "master_platform_alerts"
        const val KEY_DEPARTURE_REMINDERS = "master_departure_reminders"
        const val KEY_DISRUPTION_WARNINGS = "master_disruption_warnings"
        const val KEY_ALIGHTING_REMINDERS = "master_alighting_reminders"
        const val KEY_WALKING_SPEED = "default_walking_speed"
        const val KEY_LOW_POWER_COMMUTE = "low_power_commute_mode"
        const val KEY_GLASS_INTENSITY = "glass_intensity"
        const val KEY_START_AT_LOCATION = "start_at_current_location"
        const val KEY_LOCATION_PROMPT_SHOWN = "location_prompt_shown"
        const val KEY_LAST_FROM = "last_from_station"
        const val KEY_LAST_TO = "last_to_station"
        const val KEY_NOTIFIED_ALERTS = "notified_alert_keys"
        const val KEY_BOARD_STATION = "board_station"
        const val KEY_LAST_SEEN_UPDATE_VERSION = "last_seen_update_version"
        const val KEY_ALERTS_HINT_DISMISSED = "alerts_hint_dismissed"
        const val ALERT_KEY_SEPARATOR = "\n"
    }
}
