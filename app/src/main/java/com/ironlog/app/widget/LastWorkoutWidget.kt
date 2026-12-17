package com.ironlog.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ironlog.app.IronlogApp
import com.ironlog.app.MainActivity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.completedSetCount
import com.ironlog.app.domain.computeRecords
import com.ironlog.app.domain.formatDuration
import com.ironlog.app.domain.formatVolume
import com.ironlog.app.domain.newRecords
import com.ironlog.app.domain.workoutVolumeKg
import com.ironlog.app.ui.exercises.formatAgo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** The newest finished workout, with the numbers its workout screen shows. */
data class LastWorkout(
    val id: Long,
    val name: String,
    val endedAt: Long,
    val durationMs: Long,
    /** Done sets, warm-ups included. */
    val sets: Int,
    /** Volume of the done working sets. */
    val volumeKg: Double,
    /** Records it set against every workout before it; an exercise's first session sets none. */
    val records: Int,
)

/**
 * The newest finished workout, counted the way its workout screen counts: sets, volume, and the
 * records each exercise beat compared with all earlier workouts.
 */
fun lastWorkoutOf(workouts: List<WorkoutWithExercises>): LastWorkout? {
    val finished = workouts.filter { it.workout.endedAt != null }
    val last = finished.maxWithOrNull(compareBy({ it.workout.startedAt }, { it.workout.id })) ?: return null
    val before = finished.filter { it.workout.startedAt < last.workout.startedAt }
    val records = last.exercises.groupBy { it.exercise.id }.entries.sumOf { (exerciseId, rows) ->
        val earlier = before.flatMap { w -> w.exercises.filter { it.exercise.id == exerciseId }.flatMap { it.sets } }
        newRecords(rows.first().exercise.type, computeRecords(earlier), computeRecords(rows.flatMap { it.sets })).size
    }
    val ended = last.workout.endedAt!!
    return LastWorkout(
        id = last.workout.id,
        name = last.workout.name,
        endedAt = ended,
        durationMs = ended - last.workout.startedAt,
        sets = completedSetCount(last),
        volumeKg = workoutVolumeKg(last),
        records = records,
    )
}

/** "1 record", "3 records". */
fun recordsText(records: Int): String = if (records == 1) "1 record" else "$records records"

/** From this width the numbers sit in one row under the name. */
private val WideMinWidth = 250.dp

private val LastSizes = setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp))

/** Home screen widget: the last workout's name, day, time, sets, volume and new records. */
class LastWorkoutWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(LastSizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = (context.applicationContext as IronlogApp).container
        val latest = c.workouts.observeFinished().map(::lastWorkoutOf)
        val first = latest.first()
        val firstSettings = c.settings.settings.first()
        val wallpaper = wallpaperLook(context)
        provideContent {
            val last by remember { latest }.collectAsState(initial = first)
            val st by c.settings.settings.collectAsState(initial = firstSettings)
            val options = optionsIn(currentState(), WidgetKind.LAST_WORKOUT) as LastWorkoutOptions
            WidgetTheme(widgetLook(st, options.common, wallpaper)) {
                LastWorkoutContent(
                    last = last,
                    unit = st.unit,
                    now = System.currentTimeMillis(),
                    open = ::launchAction,
                    openApp = actionStartActivity<MainActivity>(),
                    options = options,
                )
            }
        }
    }
}

class LastWorkoutWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LastWorkoutWidget()
}

@Composable
fun LastWorkoutContent(
    last: LastWorkout?,
    unit: WeightUnit,
    now: Long,
    open: (LaunchRequest) -> Action,
    openApp: Action,
    options: LastWorkoutOptions = LastWorkoutOptions(),
) {
    val colors = GlanceTheme.colors
    val wide = LocalSize.current.width >= WideMinWidth
    val labelStyle = TextStyle(color = colors.onSurfaceVariant, fontSize = LabelSize)
    val nameStyle = TextStyle(color = colors.onSurface, fontSize = TitleSize, fontWeight = FontWeight.Medium)
    val numberStyle = TextStyle(color = colors.onSurface, fontSize = BodySize)
    val recordStyle = TextStyle(color = colors.primary, fontSize = BodySize, fontWeight = FontWeight.Medium)
    if (last == null) {
        WidgetFrame(options.common, openApp) {
            Text("Last workout", style = labelStyle, maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Text("No workouts yet", style = nameStyle, maxLines = 2)
        }
        return
    }
    val day = formatAgo(last.endedAt, now)
    val time = formatDuration(last.durationMs)
    val volume = formatVolume(last.volumeKg, unit)
    WidgetFrame(options.common, open(LaunchRequest.OpenWorkout(last.id))) {
        if (wide) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Last workout", GlanceModifier.defaultWeight(), style = labelStyle, maxLines = 1)
                Text(day, style = labelStyle, maxLines = 1)
            }
            Text(last.name, style = nameStyle, maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(time, GlanceModifier.defaultWeight(), style = numberStyle, maxLines = 1)
                Text(if (last.sets == 1) "1 set" else "${last.sets} sets", GlanceModifier.defaultWeight(), style = numberStyle, maxLines = 1)
                Text(volume, GlanceModifier.defaultWeight(), style = numberStyle, maxLines = 1)
                if (last.records > 0) {
                    Text(recordsText(last.records), GlanceModifier.defaultWeight(), style = recordStyle, maxLines = 1)
                } else {
                    Spacer(GlanceModifier.defaultWeight())
                }
            }
        } else {
            Text(last.name, style = nameStyle, maxLines = 1)
            Text(day, style = labelStyle, maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Text(volume, style = numberStyle, maxLines = 1)
            Row(GlanceModifier.fillMaxWidth()) {
                Text(time, style = labelStyle, maxLines = 1)
                if (last.records > 0) {
                    Spacer(GlanceModifier.width(8.dp))
                    Text(recordsText(last.records), style = TextStyle(color = colors.primary, fontSize = LabelSize), maxLines = 1)
                }
            }
        }
    }
}
