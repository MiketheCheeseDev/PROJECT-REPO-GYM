package com.ironlog.app.widget

import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutExerciseWithSets
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.ui.body.FigureView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class MuscleWidgetDataTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 17)
    private val now = today.atTime(20, 0).toInstant(zone).toEpochMilli()

    private fun workout(id: Long, daysAgo: Long, vararg muscles: Pair<MuscleGroup, Int>): WorkoutWithExercises {
        val start = today.minusDays(daysAgo).atTime(9, 0).toInstant(zone).toEpochMilli()
        return WorkoutWithExercises(
            WorkoutEntity(id = id, name = "W$id", startedAt = start, endedAt = start + 3_600_000),
            muscles.mapIndexed { i, (muscle, sets) ->
                val exId = id * 100 + i
                WorkoutExerciseWithSets(
                    WorkoutExerciseEntity(id = exId, workoutId = id, exerciseId = exId, position = i),
                    ExerciseEntity(id = exId, name = muscle.label, muscle = muscle, equipment = Equipment.entries.first()),
                    (0 until sets).map { WorkoutSetEntity(workoutExerciseId = exId, position = it, weightKg = 50.0, reps = 8, done = true) },
                )
            },
        )
    }

    @Test fun onlyThePeriodCounts() {
        val old = workout(1, 10, MuscleGroup.QUADS to 4)
        val recent = workout(2, 2, MuscleGroup.CHEST to 2)
        val week = muscleIntensity(listOf(old, recent), now, 7, zone)
        assertEquals(mapOf(MuscleGroup.CHEST to 1f), week)
        val month = muscleIntensity(listOf(old, recent), now, 30, zone)
        assertEquals(1f, month[MuscleGroup.QUADS])
        assertEquals(0.5f, month[MuscleGroup.CHEST])
    }

    @Test fun runningWorkoutDoesNotCount() {
        val running = workout(1, 0, MuscleGroup.CHEST to 3).let { it.copy(workout = it.workout.copy(endedAt = null)) }
        assertTrue(muscleIntensity(listOf(running), now, 7, zone).isEmpty())
    }

    @Test fun topThreeInOrder() {
        val intensity = mapOf(MuscleGroup.CHEST to 0.5f, MuscleGroup.LATS to 1f, MuscleGroup.QUADS to 0.25f, MuscleGroup.BICEPS to 0.75f)
        assertEquals(listOf(MuscleGroup.LATS, MuscleGroup.BICEPS, MuscleGroup.CHEST), topMuscles(intensity))
        assertEquals(emptyList<MuscleGroup>(), topMuscles(emptyMap()))
    }

    @Test fun narrowBothPicksTheBusierView() {
        val lats = mapOf(MuscleGroup.LATS to 1f)
        assertEquals(listOf(FigureView.BACK), widgetView(FigureViews.BOTH, lats, wide = false))
        assertEquals(listOf(FigureView.FRONT, FigureView.BACK), widgetView(FigureViews.BOTH, lats, wide = true))
        assertEquals(listOf(FigureView.FRONT), widgetView(FigureViews.BOTH, emptyMap(), wide = false))
        assertEquals(listOf(FigureView.FRONT), widgetView(FigureViews.FRONT, lats, wide = true))
        assertEquals(listOf(FigureView.BACK), widgetView(FigureViews.BACK, emptyMap(), wide = false))
    }
}
