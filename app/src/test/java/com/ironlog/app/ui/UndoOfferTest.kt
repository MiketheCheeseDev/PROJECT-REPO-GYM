package com.ironlog.app.ui

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.AppContainer
import com.ironlog.app.data.coach.HttpResponse
import com.ironlog.app.data.coach.HttpTransport
import com.ironlog.app.data.coach.MemoryKeyStore
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.ui.workout.ActiveWorkoutViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals

/** Removing in a workout offers an undo that puts the removed rows back. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class UndoOfferTest {
    private lateinit var c: AppContainer
    private var vm: ActiveWorkoutViewModel? = null

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        c = AppContainer(
            context,
            database = IronlogDatabase.inMemory(context),
            apiKeys = MemoryKeyStore(),
            transport = HttpTransport { HttpResponse(500, "") },
        )
        runBlocking { c.exercises.ensureSeeded() }
    }

    @After fun tearDown() {
        vm?.viewModelScope?.cancel()
        c.database.close()
    }

    private fun idleUntil(condition: () -> Boolean) {
        repeat(300) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(10)
        }
        error("timed out")
    }

    private fun start(): ActiveWorkoutViewModel = runBlocking {
        val all = c.exercises.observeAll().first()
        val id = c.workouts.startEmpty()
        c.workouts.addExercises(id, listOf("Bench Press (Barbell)", "Squat (Barbell)").map { n -> all.first { it.name == n }.id })
        c.workouts.addSet(c.workouts.getFull(id)!!.orderedExercises.first().workoutExercise.id)
        ActiveWorkoutViewModel(c, id).also { vm = it; idleUntil { it.workout.value != null } }
    }

    @Test fun deletingASetOffersUndo() {
        val vm = start()
        val bench = vm.workout.value!!.orderedExercises.first()
        vm.deleteSet(bench.orderedSets.last().id)
        idleUntil { vm.workout.value!!.orderedExercises.first().sets.size == 1 }
        val o = runBlocking { withTimeout(2_000) { vm.undo.first() } }
        assertEquals("Set deleted", o.message)
        vm.undo(o)
        idleUntil { vm.workout.value!!.orderedExercises.first().sets.size == 2 }
    }

    @Test fun removingAnExerciseNamesItAndOffersUndo() {
        val vm = start()
        val bench = vm.workout.value!!.orderedExercises.first()
        vm.remove(bench.workoutExercise.id)
        idleUntil { vm.workout.value!!.orderedExercises.size == 1 }
        val o = runBlocking { withTimeout(2_000) { vm.undo.first() } }
        assertEquals("Bench Press (Barbell) removed", o.message)
        vm.undo(o)
        idleUntil { vm.workout.value!!.orderedExercises.map { it.exercise.name } == listOf("Bench Press (Barbell)", "Squat (Barbell)") }
    }
}
