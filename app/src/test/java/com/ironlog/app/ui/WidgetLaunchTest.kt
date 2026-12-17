package com.ironlog.app.ui

import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.IronlogApp
import com.ironlog.app.MainActivity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.model.RoutineDraft
import com.ironlog.app.widget.LAUNCH_EXTRA
import com.ironlog.app.widget.LaunchRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A widget tap opens the app on the workout it starts, once. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WidgetLaunchTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<IronlogApp>()

    @Test fun startFromWidgetOpensTheWorkoutAndRecreatingDoesNotStartAgain() {
        val routine = runBlocking { app.container.routines.save(RoutineDraft(name = "Leg day")) }
        val intent = Intent(app, MainActivity::class.java)
            .putExtra(LAUNCH_EXTRA, LaunchRequest.StartRoutine(routine).encode())

        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Finish").fetchSemanticsNodes().isNotEmpty() }
            val active = runBlocking { app.container.workouts.getActive() }!!
            assertEquals(routine, active.routineId)

            runBlocking { app.container.workouts.delete(active.id) }
            scenario.recreate()
            rule.waitForIdle()
            assertNull("recreating must not start the routine again", runBlocking { app.container.workouts.getActive() })
        }
    }

    @Test fun lastWorkoutWidgetOpensTheFinishedWorkout() {
        val id = runBlocking {
            app.container.database.workoutDao().insertWorkout(WorkoutEntity(name = "Bench evening", startedAt = 1_000_000L, endedAt = 4_000_000L))
        }
        val intent = Intent(app, MainActivity::class.java).putExtra(LAUNCH_EXTRA, LaunchRequest.OpenWorkout(id).encode())

        ActivityScenario.launch<MainActivity>(intent).use {
            rule.waitUntil(10_000) { rule.onAllNodesWithText("Bench evening").fetchSemanticsNodes().isNotEmpty() }
            assertNull("opening a finished workout must not start one", runBlocking { app.container.workouts.getActive() })
        }
    }
}
