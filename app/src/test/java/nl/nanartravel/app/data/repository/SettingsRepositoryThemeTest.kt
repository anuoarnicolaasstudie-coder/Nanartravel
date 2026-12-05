package nl.nanartravel.app.data.repository

import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import nl.nanartravel.app.ui.design.GlassThemeStyle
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

    private class FakeDataStore : DataStore<Preferences> {
        val state = MutableStateFlow<Preferences>(emptyPreferences())
        override val data: Flow<Preferences> = state.asStateFlow()
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    @Test
    fun `defaults to DARK_AMOLED appearance and OBSIDIAN glass style`() = runTest {
        val fakePrefs = FakePrefs()
        val fakeDataStore = FakeDataStore()
        val repo = SettingsRepository(null, fakePrefs, fakeDataStore, backgroundScope)

        assertEquals(AppearanceMode.DARK_AMOLED, repo.appearanceMode.value)
        assertEquals(GlassThemeStyle.OBSIDIAN, repo.glassThemeStyle.value)
        assertEquals(ThemeMode.DARK, repo.themeMode.value)
    }

    @Test
    fun `updating appearance and glass style updates state flows`() = runTest {
        val fakePrefs = FakePrefs()
        val fakeDataStore = FakeDataStore()
        val repo = SettingsRepository(null, fakePrefs, fakeDataStore, backgroundScope)

        repo.setAppearanceMode(AppearanceMode.LIGHT)
        assertEquals(AppearanceMode.LIGHT, repo.appearanceMode.value)
        assertEquals(ThemeMode.LIGHT, repo.themeMode.value)

        repo.setGlassThemeStyle(GlassThemeStyle.COBALT)
        assertEquals(GlassThemeStyle.COBALT, repo.glassThemeStyle.value)

        repo.setGlassThemeStyle(GlassThemeStyle.BORDEAUX)
        assertEquals(GlassThemeStyle.BORDEAUX, repo.glassThemeStyle.value)

        repo.setGlassThemeStyle(GlassThemeStyle.COPPER)
        assertEquals(GlassThemeStyle.COPPER, repo.glassThemeStyle.value)

        repo.setThemeMode(ThemeMode.DARK)
        assertEquals(AppearanceMode.DARK_AMOLED, repo.appearanceMode.value)
        assertEquals(ThemeMode.DARK, repo.themeMode.value)
    }
}
