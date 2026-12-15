package com.ironlog.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ironlog.app.data.coach.DEFAULT_COACH_MODEL
import com.ironlog.app.data.model.Accent
import com.ironlog.app.data.model.ThemeMode
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.RankStandard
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
    /** Plate calculator: bar weight and the plates the gym has, per unit, in that unit. */
    val barKg: Double = 20.0,
    val barLb: Double = 45.0,
    val platesKg: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
    val platesLb: List<Double> = listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5),
    /** Threshold table for strength ranks; null until the owner picks one. */
    val rankStandard: RankStandard? = null,
    /** Show a suggested weight and reps above each lift in a running workout. */
    val showTargets: Boolean = true,
    /** Gemini model the coach asks. */
    val coachModel: String = DEFAULT_COACH_MODEL,
    /** The user agreed that questions and a training summary go to Google. */
    val coachConsent: Boolean = false,
) {
    fun barFor(unit: WeightUnit): Double = if (unit == WeightUnit.KG) barKg else barLb
    fun platesFor(unit: WeightUnit): List<Double> = if (unit == WeightUnit.KG) platesKg else platesLb
}

/** Plate sizes offered in settings, largest first. */
fun standardPlates(unit: WeightUnit): List<Double> = when (unit) {
    WeightUnit.KG -> listOf(50.0, 25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 2.0, 1.25, 1.0, 0.5, 0.25)
    WeightUnit.LB -> listOf(100.0, 55.0, 45.0, 35.0, 25.0, 15.0, 10.0, 5.0, 2.5, 1.25)
}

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
        val barKg = doublePreferencesKey("bar_kg")
        val barLb = doublePreferencesKey("bar_lb")
        val platesKg = stringPreferencesKey("plates_kg")
        val platesLb = stringPreferencesKey("plates_lb")
        val seedVersion = intPreferencesKey("seed_version")
        val rankStandard = stringPreferencesKey("rank_standard")
        val showTargets = booleanPreferencesKey("show_targets")
        val coachModel = stringPreferencesKey("coach_model")
        val coachConsent = booleanPreferencesKey("coach_consent")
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
            barKg = this[Keys.barKg] ?: d.barKg,
            barLb = this[Keys.barLb] ?: d.barLb,
            platesKg = this[Keys.platesKg]?.let(::parsePlates) ?: d.platesKg,
            platesLb = this[Keys.platesLb]?.let(::parsePlates) ?: d.platesLb,
            rankStandard = this[Keys.rankStandard]?.let { n -> RankStandard.entries.firstOrNull { it.name == n } },
            showTargets = this[Keys.showTargets] ?: d.showTargets,
            coachModel = this[Keys.coachModel] ?: d.coachModel,
            coachConsent = this[Keys.coachConsent] ?: d.coachConsent,
        )
    }

    suspend fun setUnit(value: WeightUnit) = context.dataStore.edit { it[Keys.unit] = value.name }
    suspend fun setThemeMode(value: ThemeMode) = context.dataStore.edit { it[Keys.theme] = value.name }
    suspend fun setAccent(value: Accent) = context.dataStore.edit { it[Keys.accent] = value.name }
    suspend fun setDynamicColor(value: Boolean) = context.dataStore.edit { it[Keys.dynamicColor] = value }
    suspend fun setDefaultRest(seconds: Int) = context.dataStore.edit { it[Keys.defaultRest] = seconds }
    suspend fun setRestTimerEnabled(value: Boolean) = context.dataStore.edit { it[Keys.restTimer] = value }
    suspend fun setKeepScreenOn(value: Boolean) = context.dataStore.edit { it[Keys.keepScreenOn] = value }
    suspend fun setRankStandard(value: RankStandard) = context.dataStore.edit { it[Keys.rankStandard] = value.name }
    suspend fun setShowTargets(value: Boolean) = context.dataStore.edit { it[Keys.showTargets] = value }
    suspend fun setCoachModel(value: String) = context.dataStore.edit { it[Keys.coachModel] = value }
    suspend fun setCoachConsent(value: Boolean) = context.dataStore.edit { it[Keys.coachConsent] = value }

    suspend fun setBar(unit: WeightUnit, weight: Double) = context.dataStore.edit {
        it[if (unit == WeightUnit.KG) Keys.barKg else Keys.barLb] = weight
    }

    suspend fun setPlates(unit: WeightUnit, plates: List<Double>) = context.dataStore.edit {
        it[if (unit == WeightUnit.KG) Keys.platesKg else Keys.platesLb] =
            plates.distinct().sortedDescending().joinToString(",")
    }

    /** Version of the built-in exercise data applied to this install (see ExerciseRepository). */
    suspend fun seedVersion(): Int = context.dataStore.data.first()[Keys.seedVersion] ?: 0

    suspend fun setSeedVersion(version: Int) = context.dataStore.edit { it[Keys.seedVersion] = version }
}

private fun parsePlates(text: String): List<Double> =
    text.split(',').mapNotNull { it.toDoubleOrNull() }.filter { it > 0 }

private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
