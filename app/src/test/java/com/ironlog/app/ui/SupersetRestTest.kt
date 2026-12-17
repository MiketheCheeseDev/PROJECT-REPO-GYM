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

/** Review focus: in a superset the rest timer waits for the last exercise. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SupersetRestTest {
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
        repeat(200) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(10)
        }
        error("timed out")
    }

    @Test fun restStartsOnlyAfterTheLastExerciseOfASuperset() = runBlocking {
        val all = c.exercises.observeAll().first()
        val names = listOf("Bench Press (Barbell)", "Bicep Curl (Dumbbell)", "Squat (Barbell)")
        val id = c.workouts.startEmpty()
        c.workouts.addExercises(id, names.map { n -> all.first { it.name == n }.id })
        val first = c.workouts.getFull(id)!!.orderedExercises.first().workoutExercise.id
        c.workouts.linkSupersetWithNext(id, first)
        c.workouts.getFull(id)!!.orderedExercises.forEach { e ->
            e.orderedSets.forEach { c.workouts.updateSet(it.copy(weightKg = 20.0, reps = 10)) }
        }

        val vm = ActiveWorkoutViewModel(c, id).also { this@SupersetRestTest.vm = it }
        idleUntil { vm.workout.value != null }
        val (a, b, squat) = vm.workout.value!!.orderedExercises

        assertNull(vm.toggleDone(a, a.orderedSets.first(), null, Settings()))
        assertNull("no rest inside a superset", c.restTimer.state.value)

        assertNull(vm.toggleDone(b, b.orderedSets.first(), null, Settings()))
        assertNotNull("rest after the last exercise of the superset", c.restTimer.state.value)

        c.restTimer.skip()
        assertNull(vm.toggleDone(squat, squat.orderedSets.first(), null, Settings()))
        assertNotNull("rest as before outside a superset", c.restTimer.state.value)
    }
}
