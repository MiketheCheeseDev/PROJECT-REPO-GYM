package com.ironlog.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.IronlogApp
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.GoalEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.GoalKind
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.RoutineDraft
import com.ironlog.app.data.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Pictures of the home screen widget on a plain backdrop, drawn from the RemoteViews a launcher
 * would get. Run with the screenshot tour: -Pscreenshots.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetPictureTest {
    private val app get() = ApplicationProvider.getApplicationContext<IronlogApp>()
    private val outDir = File(System.getProperty("ironlog.screenshotDir") ?: "build/screenshots")

    @Before fun checkEnabled() = assumeTrue(System.getProperty("ironlog.screenshots") == "true")

    @OptIn(ExperimentalGlanceApi::class)
    private fun picture(name: String, size: DpSize, options: WidgetOptions? = null, widget: GlanceAppWidget = IronlogWidget()): Unit = runBlocking {
        val density = app.resources.displayMetrics.density
        val w = (size.width.value * density).toInt()
        val h = (size.height.value * density).toInt()
        val views = widget.compose(app, size = size, state = options?.let(::optionsState))
        val view = views.apply(app, FrameLayout(app))
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        val margin = (MARGIN_DP * density).toInt()
        val bitmap = Bitmap.createBitmap(w + 2 * margin, h + 2 * margin, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(BACKDROP)
        canvas.translate(margin.toFloat(), margin.toFloat())
        view.draw(canvas)
        outDir.mkdirs()
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Unit
    }

    @Test fun widgetPictures(): Unit = runBlocking {
        val c = app.container
        val push = c.routines.save(RoutineDraft(name = "Push day"))
        c.routines.save(RoutineDraft(name = "Pull day"))
        c.routines.save(RoutineDraft(name = "Leg day"))
        c.database.goalDao().insert(GoalEntity(kind = GoalKind.WEEKLY_WORKOUTS, target = 4.0, createdAt = 0))
        // Workouts on the days of this week before today; the latest used Push day.
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        // Two earlier weeks that met the goal of 4, for the streak.
        val earlier = (1L..2L).flatMap { week -> listOf(0L, 1L, 3L, 5L).map { monday.minusWeeks(week).plusDays(it) } }
        (earlier + generateSequence(monday) { it.plusDays(2) }.takeWhile { it.isBefore(today) }).forEach { day ->
            val start = day.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
            c.database.workoutDao().insertWorkout(WorkoutEntity(name = "Push day", startedAt = start, endedAt = start + HOUR, routineId = push))
        }

        picture("40-widget-next", DpSize(320.dp, 160.dp))
        picture("40b-week-soft", DpSize(320.dp, 160.dp), WeekOptions(CommonOptions(background = WidgetBackground.SOFT)))
        picture("41-widget-narrow", DpSize(220.dp, 110.dp))
        picture("41b-week-low", DpSize(180.dp, 60.dp))
        val running = c.workouts.startEmpty()
        picture("42-widget-running", DpSize(320.dp, 160.dp))
        c.workouts.delete(running)
        c.settings.setThemeMode(ThemeMode.LIGHT)
        picture("43-widget-light", DpSize(320.dp, 160.dp))
        c.settings.setThemeMode(ThemeMode.DARK)

        picture("44-start", DpSize(180.dp, 80.dp), widget = StartWidget())
        picture("44b-start-square", DpSize(150.dp, 150.dp), widget = StartWidget())
        picture("44c-start-button", DpSize(70.dp, 70.dp), widget = StartWidget())
        val running2 = c.workouts.startEmpty()
        picture("45-start-running", DpSize(180.dp, 80.dp), widget = StartWidget())
        c.workouts.delete(running2)

        // Bench press last week and this morning, heavier this morning: three records.
        val dao = c.database.workoutDao()
        val bench = c.database.exerciseDao().insert(ExerciseEntity(name = "Bench press", muscle = MuscleGroup.entries.first(), equipment = Equipment.entries.first()))
        suspend fun benchWorkout(day: LocalDate, hour: Int, minutes: Long, kg: Double, reps: List<Int>) {
            val start = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
            val id = dao.insertWorkout(WorkoutEntity(name = "Push day", startedAt = start, endedAt = start + minutes * MINUTE, routineId = push))
            val ex = dao.insertExercise(WorkoutExerciseEntity(workoutId = id, exerciseId = bench, position = 0))
            dao.insertSets(reps.mapIndexed { i, r -> WorkoutSetEntity(workoutExerciseId = ex, position = i, weightKg = kg, reps = r, done = true) })
        }
        benchWorkout(today.minusDays(8), 18, 50, 80.0, listOf(8, 8, 8))
        benchWorkout(today, 7, 56, 85.0, listOf(8, 8, 7, 6))
        picture("46-last-workout", DpSize(320.dp, 160.dp), widget = LastWorkoutWidget())
        picture("47-last-workout-small", DpSize(150.dp, 150.dp), widget = LastWorkoutWidget())

        // A leg and back day two days ago, so the figure shows more than the bench press.
        val exerciseDao = c.database.exerciseDao()
        val more = listOf(MuscleGroup.TRICEPS to 3, MuscleGroup.FRONT_DELTS to 3, MuscleGroup.QUADS to 5, MuscleGroup.LATS to 2, MuscleGroup.HAMSTRINGS to 3)
        val legStart = today.minusDays(2).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        val legId = dao.insertWorkout(WorkoutEntity(name = "Leg day", startedAt = legStart, endedAt = legStart + HOUR))
        more.forEachIndexed { i, (muscle, sets) ->
            val exId = exerciseDao.insert(ExerciseEntity(name = muscle.label, muscle = muscle, equipment = Equipment.entries.first()))
            val weId = dao.insertExercise(WorkoutExerciseEntity(workoutId = legId, exerciseId = exId, position = i))
            dao.insertSets((0 until sets).map { WorkoutSetEntity(workoutExerciseId = weId, position = it, weightKg = 60.0, reps = 10, done = true) })
        }
        picture("48-muscles", DpSize(150.dp, 150.dp), widget = MusclesWidget())
        picture("48b-muscles-wide", DpSize(320.dp, 160.dp), widget = MusclesWidget())

        c.body.addTypes(listOf("Body weight" to "kg"))
        val weight = c.body.observeTypes().first().first { it.name == "Body weight" }.id
        listOf(25L to 81.0, 20L to 80.6, 15L to 80.3, 10L to 80.4, 5L to 79.9, 0L to 79.5).forEach { (daysAgo, kg) ->
            c.body.log(mapOf(weight to kg), takenAt = today.minusDays(daysAgo).atTime(7, 0).atZone(zone).toInstant().toEpochMilli())
        }
        picture("49-measurement", DpSize(150.dp, 150.dp), widget = MeasurementWidget())
        picture("49b-measurement-small", DpSize(180.dp, 60.dp), widget = MeasurementWidget())
        picture("49c-measurement-wide", DpSize(320.dp, 160.dp), widget = MeasurementWidget())

        xiaomiSizes()
    }

    /**
     * Every widget at its smallest and its target size on the Xiaomi 14T: 393 dp wide with 5 columns
     * (the tightest cells) and 443 dp wide with 4, each at font scale 1 and 1.3. A launcher cell is
     * the screen split into columns and six rows below the status bar; a widget loses 16 dp of it.
     */
    private fun xiaomiSizes() {
        data class Screen(val name: String, val cellW: Float, val cellH: Float)
        val screens = listOf(Screen("393", 393f / 5, (875f - 200f) / 6), Screen("443", 443f / 4, (986f - 200f) / 6))
        // Smallest size (from the provider's minimum resize) and target cells, per widget.
        val widgets = listOf(
            Triple("week", IronlogWidget(), DpSize(180.dp, 60.dp) to (4 to 2)),
            Triple("start", StartWidget(), DpSize(40.dp, 40.dp) to (2 to 1)),
            Triple("last", LastWorkoutWidget(), DpSize(110.dp, 110.dp) to (4 to 2)),
            Triple("muscles", MusclesWidget(), DpSize(110.dp, 110.dp) to (2 to 2)),
            Triple("measurement", MeasurementWidget(), DpSize(110.dp, 40.dp) to (2 to 2)),
        )
        fun cells(minDp: Float, cell: Float) = kotlin.math.ceil((minDp + CellLoss) / cell).toInt().coerceAtLeast(1)
        listOf(1f, 1.3f).forEach { scale ->
            RuntimeEnvironment.setFontScale(scale)
            screens.forEach { screen ->
                widgets.forEach { (name, widget, sizes) ->
                    val (min, target) = sizes
                    val smallest = cells(min.width.value, screen.cellW) to cells(min.height.value, screen.cellH)
                    listOf(smallest, target).distinct().forEach { (cols, rows) ->
                        val size = DpSize((cols * screen.cellW - CellLoss).dp, (rows * screen.cellH - CellLoss).dp)
                        picture("14t-$name-${screen.name}-${cols}x$rows-$scale", size, widget = widget)
                    }
                }
            }
        }
        RuntimeEnvironment.setFontScale(1f)
    }

    private companion object {
        const val MARGIN_DP = 16
        const val HOUR = 3_600_000L
        const val MINUTE = 60_000L
        const val CellLoss = 16f
        const val BACKDROP = 0xFF3A4A5C.toInt()
    }
}
