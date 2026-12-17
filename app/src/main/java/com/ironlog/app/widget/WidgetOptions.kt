package com.ironlog.app.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Colours of a placed widget: like the app, always light, always dark, or the wallpaper's (Android 12+). */
enum class WidgetTheme { APP, LIGHT, DARK, WALLPAPER }

/** How much of the home screen shows through. Never clearer than 60 %, so text stays readable. */
enum class WidgetBackground(val alpha: Float) { SOLID(1f), STRONG(0.8f), SOFT(0.6f) }

/** Accent of a placed widget: the app's, or the wallpaper's (Android 12+). */
enum class WidgetAccent { APP, WALLPAPER }

@Serializable
data class CommonOptions(
    val theme: WidgetTheme = WidgetTheme.APP,
    val background: WidgetBackground = WidgetBackground.SOLID,
    val accent: WidgetAccent = WidgetAccent.APP,
)

/** What a placed widget shows and how; one per widget, in its Glance state. */
@Serializable
sealed interface WidgetOptions {
    val common: CommonOptions
}

enum class WeekBottom { NEXT_ROUTINE, QUICK_START, NOTHING }

@Serializable
@SerialName("week")
data class WeekOptions(
    override val common: CommonOptions = CommonOptions(),
    val bottom: WeekBottom = WeekBottom.NEXT_ROUTINE,
    val streak: Boolean = true,
) : WidgetOptions

/** Which routine a start widget starts. */
@Serializable
sealed interface RoutineChoice {
    /** The routine after the one used last, in list order. */
    @Serializable
    @SerialName("next")
    data object Next : RoutineChoice

    /** An empty workout. */
    @Serializable
    @SerialName("empty")
    data object Empty : RoutineChoice

    @Serializable
    @SerialName("fixed")
    data class Fixed(val id: Long) : RoutineChoice
}

@Serializable
@SerialName("start")
data class StartOptions(
    override val common: CommonOptions = CommonOptions(),
    val routine: RoutineChoice = RoutineChoice.Next,
) : WidgetOptions

enum class FigureViews { BOTH, FRONT, BACK }

@Serializable
@SerialName("muscles")
data class MuscleOptions(
    override val common: CommonOptions = CommonOptions(),
    val days: Int = 7,
    val views: FigureViews = FigureViews.BOTH,
) : WidgetOptions

@Serializable
@SerialName("last")
data class LastWorkoutOptions(override val common: CommonOptions = CommonOptions()) : WidgetOptions

@Serializable
@SerialName("measurement")
data class MeasurementOptions(
    override val common: CommonOptions = CommonOptions(),
    /** Null: body weight. */
    val typeId: Long? = null,
    val days: Int = 30,
) : WidgetOptions

/** The widgets the app offers. */
enum class WidgetKind(val title: String) {
    WEEK("This week"),
    START("Start"),
    LAST_WORKOUT("Last workout"),
    MUSCLES("Muscles"),
    MEASUREMENT("Measurement"),
}

fun WidgetKind.defaults(): WidgetOptions = when (this) {
    WidgetKind.WEEK -> WeekOptions()
    WidgetKind.START -> StartOptions()
    WidgetKind.LAST_WORKOUT -> LastWorkoutOptions()
    WidgetKind.MUSCLES -> MuscleOptions()
    WidgetKind.MEASUREMENT -> MeasurementOptions()
}

fun WidgetKind.widget(): GlanceAppWidget = when (this) {
    WidgetKind.WEEK -> IronlogWidget()
    WidgetKind.START -> StartWidget()
    WidgetKind.LAST_WORKOUT -> LastWorkoutWidget()
    WidgetKind.MUSCLES -> MusclesWidget()
    WidgetKind.MEASUREMENT -> MeasurementWidget()
}

fun WidgetKind.receiver(): Class<out GlanceAppWidgetReceiver> = when (this) {
    WidgetKind.WEEK -> IronlogWidgetReceiver::class.java
    WidgetKind.START -> StartWidgetReceiver::class.java
    WidgetKind.LAST_WORKOUT -> LastWorkoutWidgetReceiver::class.java
    WidgetKind.MUSCLES -> MusclesWidgetReceiver::class.java
    WidgetKind.MEASUREMENT -> MeasurementWidgetReceiver::class.java
}

private val OptionsJson = Json { ignoreUnknownKeys = true }

private val OptionsKey = stringPreferencesKey("options")

fun encodeOptions(options: WidgetOptions): String = OptionsJson.encodeToString(WidgetOptions.serializer(), options)

/** Any kind's options, or null when [json] is not options. */
internal fun decodeAny(json: String): WidgetOptions? =
    runCatching { OptionsJson.decodeFromString(WidgetOptions.serializer(), json) }.getOrNull()

/** The options stored for a widget of [kind]; its defaults when none are stored or they cannot be read. */
fun decodeOptions(kind: WidgetKind, json: String?): WidgetOptions {
    val defaults = kind.defaults()
    val read = json?.let(::decodeAny) ?: return defaults
    return if (read::class == defaults::class) read else defaults
}

/** The options in a widget's Glance state, as [WidgetContent] and the like read them while drawing. */
fun optionsIn(state: Preferences, kind: WidgetKind): WidgetOptions = decodeOptions(kind, state[OptionsKey])

/** A widget state holding just [options], for drawing a widget outside the launcher (previews, pictures). */
fun optionsState(options: WidgetOptions): Preferences = mutablePreferencesOf(OptionsKey to encodeOptions(options))

suspend fun readOptions(context: Context, id: GlanceId, kind: WidgetKind): WidgetOptions =
    optionsIn(getAppWidgetState(context, PreferencesGlanceStateDefinition, id), kind)

/** Stores [options] for the widget; redraw it afterwards to show them. */
suspend fun writeOptions(context: Context, id: GlanceId, options: WidgetOptions) {
    updateAppWidgetState(context, id) { it[OptionsKey] = encodeOptions(options) }
}
