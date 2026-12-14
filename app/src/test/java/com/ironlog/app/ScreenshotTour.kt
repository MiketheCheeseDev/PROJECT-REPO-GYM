package com.ironlog.app

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.model.DraftExercise
import com.ironlog.app.data.model.DraftSet
import com.ironlog.app.data.model.RoutineDraft
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Walks through the app with sample data and saves a screenshot of every screen.
 * Run with: ./gradlew :app:testDebugUnitTest --tests '*ScreenshotTour*' -Pscreenshots
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class ScreenshotTour {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val outDir = File(System.getProperty("ironlog.screenshotDir") ?: "build/screenshots")

    @Before fun checkEnabled() {
        assumeTrue(System.getProperty("ironlog.screenshots") == "true")
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        outDir.mkdirs()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(android.graphics.Canvas(bitmap)) }
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitForText(text: String, timeout: Long = 10_000) {
        rule.waitUntil(timeout) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun seed() = runBlocking {
        val c = ApplicationProvider.getApplicationContext<IronlogApp>().container
        c.exercises.ensureSeeded()
        val all = c.database.exerciseDao().getAll()
        fun ex(name: String): ExerciseEntity = all.first { it.name == name }
        fun draft(name: String, vararg items: Pair<String, List<DraftSet>>) = RoutineDraft(
            name = name,
            exercises = items.mapIndexed { i, (n, sets) -> DraftExercise(i.toLong() * 100, ex(n), sets = sets) },
        )
        fun sets(vararg s: Triple<SetType, Double?, Int>) = s.mapIndexed { i, (t, w, r) -> DraftSet(i.toLong(), t, w, r) }
        val n = SetType.NORMAL
        c.routines.save(
            draft(
                "Push day",
                "Bench Press (Barbell)" to sets(Triple(SetType.WARMUP, 40.0, 10), Triple(n, 80.0, 8), Triple(n, 80.0, 8), Triple(n, 80.0, 7)),
                "Overhead Press (Barbell)" to sets(Triple(n, 45.0, 8), Triple(n, 45.0, 8), Triple(n, 45.0, 8)),
                "Triceps Rope Pushdown" to sets(Triple(n, 25.0, 12), Triple(n, 25.0, 12)),
                "Lateral Raise (Dumbbell)" to sets(Triple(n, 10.0, 15), Triple(n, 10.0, 15)),
            )
        )
        c.routines.save(
            draft(
                "Pull day",
                "Deadlift (Barbell)" to sets(Triple(n, 140.0, 5), Triple(n, 140.0, 5)),
                "Lat Pulldown (Cable)" to sets(Triple(n, 60.0, 10), Triple(n, 60.0, 10)),
                "Hammer Curl" to sets(Triple(n, 14.0, 12)),
            )
        )
        c.routines.save(
            draft(
                "Leg day",
                "Squat (Barbell)" to sets(Triple(n, 100.0, 5), Triple(n, 100.0, 5)),
                "Romanian Deadlift (Barbell)" to sets(Triple(n, 90.0, 8)),
                "Leg Press (Machine)" to sets(Triple(n, 180.0, 10)),
            )
        )

        // Twelve weeks of history: bench press climbs from 70 to 80 kg.
        val dao = c.database.workoutDao()
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        for (week in 11 downTo 1) {
            val push = now - week * 7 * day - 2 * day
            val bench = 70.0 + (11 - week)
            val w = dao.insertWorkout(WorkoutEntity(name = "Push day", startedAt = push, endedAt = push + 62 * 60_000))
            fun log(position: Int, name: String, vararg s: Pair<Double, Int>) = runBlocking {
                val we = dao.insertExercise(WorkoutExerciseEntity(workoutId = w, exerciseId = ex(name).id, position = position))
                dao.insertSets(s.mapIndexed { i, (kg, r) -> WorkoutSetEntity(workoutExerciseId = we, position = i, weightKg = kg, reps = r, done = true) })
            }
            log(0, "Bench Press (Barbell)", bench to 8, bench to 8, bench to 7)
            log(1, "Overhead Press (Barbell)", 42.5 to 8, 42.5 to 8, 42.5 to 7)
            log(2, "Triceps Rope Pushdown", 22.5 to 12, 22.5 to 12)
            if (week % 3 != 0) {
                val legs = push + 2 * day
                val l = dao.insertWorkout(WorkoutEntity(name = "Leg day", startedAt = legs, endedAt = legs + 55 * 60_000))
                val we = dao.insertExercise(WorkoutExerciseEntity(workoutId = l, exerciseId = ex("Squat (Barbell)").id, position = 0))
                dao.insertSets(List(3) { WorkoutSetEntity(workoutExerciseId = we, position = it, weightKg = 95.0 + (11 - week), reps = 5, done = true) })
            }
        }

        // Measurements every two weeks, and four progress photos a month apart.
        c.body.addTypes(listOf("Body weight" to "kg", "Waist" to "cm", "Left arm" to "cm", "Right arm" to "cm", "Body fat" to "%"))
        val types = c.database.bodyDao().types().associateBy { it.name }
        for (i in 0..5) {
            val at = now - (10 - 2 * i) * 7 * day
            c.body.log(
                mapOf(
                    types.getValue("Body weight").id to 82.4 - i * 0.6,
                    types.getValue("Waist").id to 88.0 - i * 0.7,
                    types.getValue("Left arm").id to 37.5 + i * 0.2,
                    types.getValue("Right arm").id to 38.0 + i * 0.2,
                ),
                at,
            )
        }
        for (i in 0..3) {
            val bytes = samplePhoto(waist = 0.30f - i * 0.02f, hue = i)
            val id = c.body.addPhoto({ ByteArrayInputStream(bytes) }, now - (3 - i) * 30 * day)
            val photo = c.database.bodyDao().photo(id)!!
            c.body.updatePhoto(photo.copy(pose = if (i == 2) "Side" else "Front"))
        }
    }

    /** A stand-in progress photo: a plain figure on a backdrop, slimmer at the waist for later ones. */
    private fun samplePhoto(waist: Float, hue: Int): ByteArray {
        val w = 900
        val h = 1200
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.rgb(196 - hue * 6, 190, 182 + hue * 4))
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(120, 92, 78) }
        canvas.drawCircle(w / 2f, 230f, 90f, paint)
        val body = android.graphics.Path().apply {
            moveTo(w * 0.28f, 360f)
            lineTo(w * 0.72f, 360f)
            lineTo(w * (0.5f + waist / 2), 700f)
            lineTo(w * 0.66f, 1200f)
            lineTo(w * 0.34f, 1200f)
            lineTo(w * (0.5f - waist / 2), 700f)
            close()
        }
        canvas.drawPath(body, paint)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    /** The screen's vertical list; chip rows scroll too, sideways. */
    private fun vScroll() = hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    private fun hasClickLabel(label: String) = SemanticsMatcher("click label $label") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    @Test fun tour() {
        seed()

        waitForText("Push day")
        shot("01-workout-home")

        // Start the routine and tick two sets.
        rule.onAllNodesWithText("Start routine").onFirst().performClick()
        waitForText("Finish")
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Tick set").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithContentDescription("Tick set")[0].performClick()
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Tick set")[0].performClick()
        rule.waitForIdle()
        shot("02-active-workout")

        // The plate calculator is opened from the menu; the dialog itself is shot by PlateCalculatorDialogTest.
        rule.onAllNodesWithContentDescription("Exercise options")[0].performClick()
        waitForText("Plate calculator")
        shot("02a-exercise-menu")
        rule.onNodeWithText("Move up").performClick() // closes the menu; the first exercise stays first

        // Exercise picker.
        rule.onNode(vScroll()).performScrollToNode(hasText("Add exercises"))
        rule.onNodeWithText("Add exercises").performClick()
        waitForText("Search exercises")
        rule.onAllNodesWithText("Ab Wheel Rollout")[0].performClick()
        shot("03-exercise-picker")
        rule.onNodeWithContentDescription("Back").performClick()
        waitForText("Finish")

        // Finish -> summary.
        rule.onAllNodesWithText("Finish").onFirst().performClick()
        waitForText("Finish workout?")
        rule.onAllNodesWithText("Finish").onLast().performClick()
        waitForText("Workout complete")
        shot("04-workout-complete")
        rule.onNodeWithContentDescription("Back").performClick()

        rule.onNodeWithText("History").performClick()
        waitForText("workouts")
        shot("05-history")

        rule.onNodeWithText("Exercises").performClick()
        waitForText("Search exercises")
        shot("06-exercises")
        rule.onAllNodesWithText("Bench Press (Barbell)")[0].performClick()
        waitForText("Personal records")
        shot("07-exercise-detail")
        rule.onNodeWithContentDescription("Back").performClick()

        rule.onNodeWithText("Profile").performClick()
        waitForText("Week streak")
        shot("08-profile")
        rule.onNodeWithText("Statistics").performClick()
        waitForText("Muscles trained")
        shot("12-statistics")
        rule.onAllNodesWithText("3 months")[0].performClick()
        rule.onNode(vScroll()).performScrollToNode(hasText("Sets per muscle"))
        shot("13-statistics-muscles")
        rule.onNode(vScroll()).performScrollToNode(hasText("Records in this period"))
        shot("14-statistics-records")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Calendar").performClick()
        waitForText("workouts on")
        shot("15-calendar")
        rule.onNodeWithContentDescription("Back").performClick()

        rule.onNodeWithContentDescription("Settings").performClick()
        waitForText("Accent colour")
        shot("09-settings")
        rule.onNode(vScroll()).performScrollToNode(hasText("Export workouts as CSV"))
        shot("09b-settings-data")
        rule.onNodeWithText("Plates you have").performClick()
        waitForText("Other")
        shot("09c-settings-plates")
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithContentDescription("Back").performClick()

        // Body: measurements, one measurement, logging, adding types.
        rule.onNodeWithText("Body").performClick()
        waitForText("Waist")
        shot("16-body-measurements")
        rule.onNodeWithText("Waist").performClick()
        waitForText("History")
        shot("17-measurement-detail")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithContentDescription("Log measurements").performClick()
        waitForText("Empty fields are skipped")
        shot("18-log-measurements")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNode(vScroll()).performScrollToNode(hasText("Add measurements"))
        rule.onNodeWithText("Add measurements").performClick()
        waitForText("Your own measurement")
        shot("19-add-measurements")
        rule.onNodeWithContentDescription("Close").performClick()

        // Photos: grid, compare side by side and with the slider, one photo.
        rule.onNodeWithText("Photos").performClick()
        waitForText("Stored only on this phone")
        rule.waitUntil(10_000) { rule.onAllNodes(hasClickLabel("Open photo")).fetchSemanticsNodes().size >= 4 }
        Thread.sleep(500) // thumbnails decode off the main thread
        shot("20-photos")
        rule.onNodeWithContentDescription("Compare photos").performClick()
        rule.onAllNodes(hasClickLabel("Pick for comparison"))[0].performClick()
        rule.onAllNodes(hasClickLabel("Pick for comparison"))[3].performClick()
        shot("21-photos-picking")
        rule.onNodeWithText("Compare").performClick()
        waitForText("days apart")
        Thread.sleep(500)
        rule.waitForIdle()
        shot("22-photo-compare")
        rule.onNodeWithText("Slider").performClick()
        Thread.sleep(500)
        shot("23-photo-compare-slider")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onAllNodes(hasClickLabel("Open photo"))[0].performClick()
        waitForText("Pose")
        Thread.sleep(500)
        shot("24-photo-detail")
        rule.onNodeWithContentDescription("Back").performClick()

        rule.onNodeWithText("Workout").performClick()
        waitForText("Pull day")
        rule.onNodeWithText("Pull day").performClick()
        waitForText("Edit routine")
        shot("10-routine-editor")
        rule.onNodeWithContentDescription("Close").performClick()

        runBlocking {
            ApplicationProvider.getApplicationContext<IronlogApp>().container.settings.setThemeMode(ThemeMode.LIGHT)
        }
        waitForText("Quick start")
        rule.waitUntil(5_000) { rule.onAllNodes(hasContentDescription("More")).fetchSemanticsNodes().isNotEmpty() }
        shot("11-light-home")
    }
}
