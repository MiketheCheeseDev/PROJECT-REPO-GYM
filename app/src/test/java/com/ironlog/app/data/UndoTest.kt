package com.ironlog.app.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.repo.ExerciseRepository
import com.ironlog.app.data.repo.WorkoutRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Removing an exercise or a set can be undone, and undo puts back exactly what was there. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class UndoTest {
    private lateinit var db: IronlogDatabase
    private lateinit var exercises: ExerciseRepository
    private lateinit var workouts: WorkoutRepository
    private var id = 0L

    @Before fun setUp() = runBlocking {
        db = IronlogDatabase.inMemory(ApplicationProvider.getApplicationContext())
        exercises = ExerciseRepository(db)
        workouts = WorkoutRepository(db) { 1_700_000_000_000L }
        exercises.ensureSeeded()
        val all = exercises.observeAll().first()
        id = workouts.startEmpty()
        workouts.addExercises(id, listOf("Bench Press (Barbell)", "Bicep Curl (Dumbbell)", "Squat (Barbell)").map { n -> all.first { it.name == n }.id })
        workouts.getFull(id)!!.orderedExercises.forEach { e ->
            workouts.addSet(e.workoutExercise.id)
            workouts.getFull(id)!!.orderedExercises.first { it.workoutExercise.id == e.workoutExercise.id }.orderedSets
                .forEachIndexed { i, s -> workouts.updateSet(s.copy(weightKg = 20.0 + i, reps = 8 + i, done = i == 0)) }
        }
    }

    @After fun tearDown() = db.close()

    private suspend fun snapshot() = workouts.getFull(id)!!.orderedExercises.map { e -> e.workoutExercise to e.orderedSets }

    @Test fun undoingADeletedSetPutsItBack() = runBlocking {
        val before = snapshot()
        val set = before[1].second[0]
        val removed = workouts.deleteSetForUndo(set.id)!!
        assertEquals(1, snapshot()[1].second.size)
        workouts.restore(removed)
        assertEquals(before, snapshot())
    }

    @Test fun undoingARemovedExerciseBringsBackItsSetsAndItsSuperset() = runBlocking {
        val first = snapshot()[0].first.id
        workouts.linkSupersetWithNext(id, first)
        val before = snapshot()
        val removed = workouts.removeExerciseForUndo(id, before[1].first.id)!!
        val after = snapshot()
        assertEquals(2, after.size)
        assertEquals("a superset of one is no superset", null, after[0].first.supersetId)
        workouts.restore(removed)
        assertEquals(before, snapshot())
    }

    @Test fun undoAfterTheWorkoutIsGoneDoesNothing() = runBlocking {
        val removed = workouts.removeExerciseForUndo(id, snapshot()[0].first.id)!!
        workouts.delete(id)
        workouts.restore(removed)
        assertEquals(null, workouts.getFull(id))
    }
}
