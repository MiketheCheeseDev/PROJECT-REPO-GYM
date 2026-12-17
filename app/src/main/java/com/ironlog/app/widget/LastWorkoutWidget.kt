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
import androidx.glance.layout.RowScope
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

/** From this width the numbers sit in rows under the name. */
private val WideMinWidth = 250.dp

/** From this height every number has room, also at a large font. */
private val TallMinHeight = 170.dp

/** From this height a wide widget lists the numbers one per row, when the font leaves room. */
private val RoomyMinHeight = 200.dp

private val LastSizes = setOf(
    DpSize(110.dp, 110.dp), DpSize(110.dp, 170.dp), DpSize(250.dp, 110.dp), DpSize(250.dp, 170.dp), DpSize(250.dp, 200.dp),
)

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
    val size = LocalSize.current
    val wide = size.width >= WideMinWidth
    val tall = size.height >= TallMinHeight
    // Header (label, name) and four rows of numbers, grown by the font size.
    val listHeight = WidgetPad * 2 + (LabelLine + BodyLine * 5) * fontScale()
    val roomy = wide && size.height >= RoomyMinHeight && listHeight <= size.height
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
    val sets = if (last.sets == 1) "1 set" else "${last.sets} sets"
    val volume = formatVolume(last.volumeKg, unit)
    val records = last.records.takeIf { it > 0 }?.let(::recordsText)

    @Composable
    fun Line(label: String, value: String, style: TextStyle = numberStyle) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, GlanceModifier.defaultWeight(), style = TextStyle(color = colors.onSurfaceVariant, fontSize = BodySize), maxLines = 1)
            Text(value, style = style, maxLines = 1)
        }
    }

    @Composable
    fun RowScope.Cell(text: String?, style: TextStyle = numberStyle) {
        if (text == null) Spacer(GlanceModifier.defaultWeight()) else Text(text, GlanceModifier.defaultWeight(), style = style, maxLines = 1)
    }

    WidgetFrame(options.common, open(LaunchRequest.OpenWorkout(last.id))) {
        when {
            wide -> {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Last workout", GlanceModifier.defaultWeight(), style = labelStyle, maxLines = 1)
                    Text(day, style = labelStyle, maxLines = 1)
                }
                Text(last.name, style = nameStyle, maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                if (roomy) {
                    val value = numberStyle.copy(fontWeight = FontWeight.Medium)
                    Line("Time", time, value)
                    Line("Volume", volume, value)
                    Line("Sets", last.sets.toString(), value)
                    if (last.records > 0) Line("Records", last.records.toString(), recordStyle)
                } else if (tall) {
                    // Two rows of two: four numbers in one row do not fit 4 cells at a large font.
                    Row(GlanceModifier.fillMaxWidth()) { Cell(time); Cell(sets) }
                    Row(GlanceModifier.fillMaxWidth()) { Cell(volume); Cell(records, recordStyle) }
                } else {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Cell(time); Cell(sets); Cell(volume); Cell(records, recordStyle)
                    }
                }
            }
            tall -> {
                Text(last.name, style = nameStyle, maxLines = 1)
                Text(day, style = labelStyle, maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                Text(volume, style = numberStyle, maxLines = 1)
                Text(time, style = labelStyle, maxLines = 1)
                records?.let { Text(it, style = TextStyle(color = colors.primary, fontSize = LabelSize), maxLines = 1) }
            }
            else -> {
                // Low: the day beside the name, and the records in place of the time when there are any.
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(last.name, GlanceModifier.defaultWeight(), style = nameStyle, maxLines = 1)
                    Spacer(GlanceModifier.width(8.dp))
                    Text(day, style = labelStyle, maxLines = 1)
                }
                Spacer(GlanceModifier.defaultWeight())
                Text(volume, style = numberStyle, maxLines = 1)
                Text(records ?: time, style = TextStyle(color = if (records != null) colors.primary else colors.onSurfaceVariant, fontSize = LabelSize), maxLines = 1)
            }
        }
    }
}
