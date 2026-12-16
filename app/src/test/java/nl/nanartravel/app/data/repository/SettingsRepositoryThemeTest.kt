package nl.nanartravel.app.data.repository

import android.content.SharedPreferences
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.UiDesignStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRepositoryThemeTest {

    private class FakePrefs : SharedPreferences {
        val map = mutableMapOf<String, Any?>()
        override fun getAll(): Map<String, *> = map
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: Set<String>?): Set<String>? = null
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(key: String?, value: String?) = apply { map[key ?: ""] = value }
            override fun putStringSet(key: String?, values: Set<String>?) = this
            override fun putInt(key: String?, value: Int) = apply { map[key ?: ""] = value }
            override fun putLong(key: String?, value: Long) = apply { map[key ?: ""] = value }
            override fun putFloat(key: String?, value: Float) = apply { map[key ?: ""] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { map[key ?: ""] = value }
            override fun remove(key: String?) = apply { map.remove(key) }
            override fun clear() = apply { map.clear() }
            override fun commit(): Boolean = true
            override fun apply() {}
        }
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    @Test
    fun `defaults to DARK_AMOLED appearance and OBSIDIAN glass style`() {
        val fakePrefs = FakePrefs()
        val repo = SettingsRepository(null, fakePrefs)

        assertEquals(AppearanceMode.DARK_AMOLED, repo.appearanceMode.value)
        assertEquals(GlassThemeStyle.OBSIDIAN, repo.glassThemeStyle.value)
        assertEquals(UiDesignStyle.LIQUID_GLASS, repo.uiDesignStyle.value)
    }

    @Test
    fun `persists uiDesignStyle and falls back safely on invalid value`() {
        val fakePrefs = FakePrefs()
        val repo = SettingsRepository(null, fakePrefs)
        assertEquals(UiDesignStyle.LIQUID_GLASS, repo.uiDesignStyle.value)

        repo.setUiDesignStyle(UiDesignStyle.BLURRED_GLASS)
        assertEquals(UiDesignStyle.BLURRED_GLASS, repo.uiDesignStyle.value)
        assertEquals("BLURRED_GLASS", fakePrefs.map["ui_design_style"])

        val reloaded = SettingsRepository(null, fakePrefs)
        assertEquals(UiDesignStyle.BLURRED_GLASS, reloaded.uiDesignStyle.value)

        val corrupted = SettingsRepository(null, FakePrefs().apply { map["ui_design_style"] = "UNKNOWN_STYLE" })
        assertEquals(UiDesignStyle.LIQUID_GLASS, corrupted.uiDesignStyle.value)
    }

    @Test
    fun `falls back to legacy theme_mode key when appearance_mode is absent`() {
        val fakePrefs = FakePrefs().apply { map["theme_mode"] = "LIGHT" }
        val repo = SettingsRepository(null, fakePrefs)

        assertEquals(AppearanceMode.LIGHT, repo.appearanceMode.value)
    }

    @Test
    fun `updating appearance and glass style updates state flows`() {
        val fakePrefs = FakePrefs()
        val repo = SettingsRepository(null, fakePrefs)

        repo.setAppearanceMode(AppearanceMode.LIGHT)
        assertEquals(AppearanceMode.LIGHT, repo.appearanceMode.value)

        repo.setGlassThemeStyle(GlassThemeStyle.COBALT)
        assertEquals(GlassThemeStyle.COBALT, repo.glassThemeStyle.value)

        repo.setGlassThemeStyle(GlassThemeStyle.BORDEAUX)
        assertEquals(GlassThemeStyle.BORDEAUX, repo.glassThemeStyle.value)

        repo.setGlassThemeStyle(GlassThemeStyle.COPPER)
        assertEquals(GlassThemeStyle.COPPER, repo.glassThemeStyle.value)

        repo.setAppearanceMode(AppearanceMode.DARK_AMOLED)
        assertEquals(AppearanceMode.DARK_AMOLED, repo.appearanceMode.value)
    }
}
