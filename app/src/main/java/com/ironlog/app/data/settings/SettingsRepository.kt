package com.ironlog.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ironlog.app.data.model.Accent
import com.ironlog.app.data.model.ThemeMode
import com.ironlog.app.data.model.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class Settings(
    val unit: WeightUnit = WeightUnit.KG,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accent: Accent = Accent.ORANGE,
    val dynamicColor: Boolean = false,
    val defaultRestSeconds: Int = 90,
    val restTimerEnabled: Boolean = true,
    val keepScreenOn: Boolean = true,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val unit = stringPreferencesKey("unit")
        val theme = stringPreferencesKey("theme")
        val accent = stringPreferencesKey("accent")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val defaultRest = intPreferencesKey("default_rest")
        val restTimer = booleanPreferencesKey("rest_timer")
        val keepScreenOn = booleanPreferencesKey("keep_screen_on")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { it.toSettings() }

    suspend fun current(): Settings = settings.first()

    private fun Preferences.toSettings(): Settings {
        val d = Settings()
        return Settings(
            unit = enumOr(this[Keys.unit], d.unit),
            themeMode = enumOr(this[Keys.theme], d.themeMode),
            accent = enumOr(this[Keys.accent], d.accent),
            dynamicColor = this[Keys.dynamicColor] ?: d.dynamicColor,
            defaultRestSeconds = this[Keys.defaultRest] ?: d.defaultRestSeconds,
            restTimerEnabled = this[Keys.restTimer] ?: d.restTimerEnabled,
            keepScreenOn = this[Keys.keepScreenOn] ?: d.keepScreenOn,
        )
    }

    suspend fun setUnit(value: WeightUnit) = context.dataStore.edit { it[Keys.unit] = value.name }
    suspend fun setThemeMode(value: ThemeMode) = context.dataStore.edit { it[Keys.theme] = value.name }
    suspend fun setAccent(value: Accent) = context.dataStore.edit { it[Keys.accent] = value.name }
    suspend fun setDynamicColor(value: Boolean) = context.dataStore.edit { it[Keys.dynamicColor] = value }
    suspend fun setDefaultRest(seconds: Int) = context.dataStore.edit { it[Keys.defaultRest] = seconds }
    suspend fun setRestTimerEnabled(value: Boolean) = context.dataStore.edit { it[Keys.restTimer] = value }
    suspend fun setKeepScreenOn(value: Boolean) = context.dataStore.edit { it[Keys.keepScreenOn] = value }
}

private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
