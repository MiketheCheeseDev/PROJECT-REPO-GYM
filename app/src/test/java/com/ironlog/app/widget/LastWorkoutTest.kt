package com.ironlog.app.widget

import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutExerciseWithSets
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.SetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastWorkoutTest {
    private val bench = ExerciseEntity(id = 1, name = "Bench press", muscle = MuscleGroup.entries.first(), equipment = Equipment.entries.first())
    private val minute = 60_000L

    private fun workout(id: Long, start: Long, end: Long?, vararg sets: Pair<Double, Int>, warmup: Pair<Double, Int>? = null) =
        WorkoutWithExercises(
            WorkoutEntity(id = id, name = "Workout $id", startedAt = start, endedAt = end),
            listOf(
                WorkoutExerciseWithSets(
                    WorkoutExerciseEntity(id = id, workoutId = id, exerciseId = bench.id, position = 0),
                    bench,
                    sets.mapIndexed { i, (kg, reps) -> WorkoutSetEntity(workoutExerciseId = id, position = i, weightKg = kg, reps = reps, done = true) } +
                        listOfNotNull(warmup?.let { (kg, reps) -> WorkoutSetEntity(workoutExerciseId = id, position = 9, type = SetType.WARMUP, weightKg = kg, reps = reps, done = true) }),
                ),
            ),
        )

    @Test fun noWorkouts() = assertNull(lastWorkoutOf(emptyList()))

    @Test fun runningWorkoutIsNotTheLast() = assertNull(lastWorkoutOf(listOf(workout(1, 0, null, 100.0 to 5))))

    @Test fun countsSetsVolumeAndRecords() {
        // Before: heavier single and more reps, but less volume in one set. Today only set volume is beaten.
        val earlier = workout(1, 0, 50 * minute, 120.0 to 1, 60.0 to 8)
        val last = workout(2, 1_000 * minute, 1_056 * minute, 100.0 to 5, 100.0 to 5, 100.0 to 5)
        val result = lastWorkoutOf(listOf(last, earlier))!!
        assertEquals(2L, result.id)
        assertEquals("Workout 2", result.name)
        assertEquals(1_056 * minute, result.endedAt)
        assertEquals(56 * minute, result.durationMs)
        assertEquals(3, result.sets)
        assertEquals(1500.0, result.volumeKg, 1e-9)
        assertEquals(1, result.records)
    }

    @Test fun firstSessionSetsNoRecords() {
        val only = workout(1, 0, 30 * minute, 100.0 to 5)
        assertEquals(0, lastWorkoutOf(listOf(only))!!.records)
    }

    /** Same numbers as the workout screen the tap opens: a warm-up is a set, but adds no volume. */
    @Test fun warmUpCountsLikeTheWorkoutScreen() {
        val only = workout(1, 0, 30 * minute, 100.0 to 5, warmup = 40.0 to 10)
        val result = lastWorkoutOf(listOf(only))!!
        assertEquals(2, result.sets)
        assertEquals(500.0, result.volumeKg, 1e-9)
    }
}
