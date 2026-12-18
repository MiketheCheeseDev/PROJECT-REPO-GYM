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
import com.ironlog.app.domain.RecordKind
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals

/** Ticking a set that beats a record marks it at once and says which record, like Hevy. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class LiveRecordWorkoutTest {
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
        c.restTimer.skip()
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

    private suspend fun benchWorkout(kg: Double, reps: Int, done: Boolean): Long {
        val bench = c.exercises.observeAll().first().first { it.name == "Bench Press (Barbell)" }
        val id = c.workouts.startEmpty()
        c.workouts.addExercises(id, listOf(bench.id))
        val set = c.workouts.getFull(id)!!.orderedExercises.single().orderedSets.single()
        c.workouts.updateSet(set.copy(weightKg = kg, reps = reps, done = done))
        return id
    }

    @Test fun tickingAHeavierSetMarksItAndSaysSo() {
        runBlocking {
            c.workouts.finish(benchWorkout(100.0, 5, done = true))
            Thread.sleep(5)
        }
        val id = runBlocking { benchWorkout(102.5, 5, done = false) }
        val vm = ActiveWorkoutViewModel(c, id).also { this.vm = it }
        idleUntil { vm.workout.value != null }
        val bench = vm.workout.value!!.orderedExercises.single()
        val set = bench.orderedSets.single()
        idleUntil { vm.recordsReady.value }
        assertNull(vm.toggleDone(bench, set, null, Settings(restTimerEnabled = false)))
        val message = runBlocking { withTimeout(2_000) { vm.celebrations.first() } }
        assertEquals("New record: heaviest weight, best est. 1RM, best set volume", message)
        idleUntil { vm.liveRecords.value[set.id] == listOf(RecordKind.HEAVIEST, RecordKind.ONE_REP_MAX, RecordKind.SET_VOLUME) }
    }
}
