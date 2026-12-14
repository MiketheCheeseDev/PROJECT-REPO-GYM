package com.ironlog.app.domain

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
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class InsightsTest {
    private val zone = ZoneOffset.UTC
    private val bench = ExerciseEntity(
        id = 1, name = "Bench", muscle = MuscleGroup.CHEST, equipment = Equipment.BARBELL,
        secondaryMuscles = listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELTS),
    )
    private val curl = ExerciseEntity(id = 2, name = "Curl", muscle = MuscleGroup.BICEPS, equipment = Equipment.DUMBBELL)
    private var nextId = 1L

    private fun set(weight: Double, reps: Int, type: SetType = SetType.NORMAL, done: Boolean = true) =
        WorkoutSetEntity(id = nextId++, workoutExerciseId = 0, position = 0, type = type, weightKg = weight, reps = reps, done = done)

    private fun workout(date: String, vararg exercises: Pair<ExerciseEntity, List<WorkoutSetEntity>>): WorkoutWithExercises {
        val start = LocalDate.parse(date).atTime(18, 0).toInstant(zone).toEpochMilli()
        val id = nextId++
        return WorkoutWithExercises(
            WorkoutEntity(id = id, name = "W$id", startedAt = start, endedAt = start + 3_600_000),
            exercises.mapIndexed { i, (e, sets) ->
                WorkoutExerciseWithSets(WorkoutExerciseEntity(id = nextId++, workoutId = id, exerciseId = e.id, position = i), e, sets)
            },
        )
    }

    @Test fun secondaryMusclesCountHalf() {
        val w = workout(
            "2026-12-01",
            bench to listOf(set(60.0, 10, SetType.WARMUP), set(100.0, 5), set(100.0, 5), set(100.0, 5, done = false)),
            curl to listOf(set(15.0, 10)),
        )
        val sets = muscleSets(listOf(w))
        assertEquals(2.0, sets[MuscleGroup.CHEST]!!, 1e-9)
        assertEquals(1.0, sets[MuscleGroup.TRICEPS]!!, 1e-9)
        assertEquals(1.0, sets[MuscleGroup.BICEPS]!!, 1e-9)
        assertEquals(null, sets[MuscleGroup.QUADS])
    }

    @Test fun muscleExercisesCountsHalfForSecondary() {
        val w = workout("2026-12-01", bench to listOf(set(100.0, 5), set(100.0, 5), set(100.0, 5)), curl to listOf(set(15.0, 10)))
        val byMuscle = muscleExercises(listOf(w))
        assertEquals(listOf(bench to 1.5), byMuscle[MuscleGroup.TRICEPS])
        assertEquals(listOf(bench to 3.0), byMuscle[MuscleGroup.CHEST])
        assertEquals(null, byMuscle[MuscleGroup.QUADS])
    }

    @Test fun muscleExercisesSortsMostSetsFirst() {
        val press = ExerciseEntity(id = 3, name = "Press", muscle = MuscleGroup.FRONT_DELTS, equipment = Equipment.BARBELL, secondaryMuscles = listOf(MuscleGroup.TRICEPS))
        val pushdown = ExerciseEntity(id = 4, name = "Pushdown", muscle = MuscleGroup.TRICEPS, equipment = Equipment.CABLE)
        val a = workout("2026-12-01", press to listOf(set(50.0, 5), set(50.0, 5)), pushdown to listOf(set(20.0, 12)))
        val b = workout("2026-12-03", pushdown to listOf(set(20.0, 12), set(20.0, 12)))
        assertEquals(listOf(pushdown to 3.0, press to 1.0), muscleExercises(listOf(a, b))[MuscleGroup.TRICEPS])
    }

    @Test fun totalsCountWorkingSetsOnly() {
        val w = workout("2026-12-01", bench to listOf(set(60.0, 10, SetType.WARMUP), set(100.0, 5), set(100.0, 4)))
        val t = periodTotals(listOf(w, w))
        assertEquals(2, t.workouts)
        assertEquals(4, t.sets)
        assertEquals(18, t.reps)
        assertEquals(1800.0, t.volumeKg, 1e-9)
        assertEquals(3_600_000, t.averageMillis)
    }

    @Test fun periodFilterCountsWholeDaysIncludingToday() {
        val today = LocalDate.parse("2026-12-14")
        val old = workout("2026-12-07", curl to listOf(set(10.0, 10)))
        val recent = workout("2026-12-08", curl to listOf(set(10.0, 10)))
        assertEquals(listOf(recent), listOf(old, recent).inPeriod(StatsPeriod.WEEK, today, zone))
        assertEquals(2, listOf(old, recent).inPeriod(StatsPeriod.ALL, today, zone).size)
    }

    @Test fun recordEventsSkipFirstSessionAndFollowEachImprovement() {
        val w1 = workout("2026-12-01", bench to listOf(set(100.0, 5)))
        val w2 = workout("2026-12-03", bench to listOf(set(105.0, 5)))
        val w3 = workout("2026-12-05", bench to listOf(set(100.0, 5)))
        val events = recordEvents(listOf(w3, w1, w2))
        assertEquals(setOf(w2.workout.id), events.map { it.workoutId }.toSet())
        assertEquals(105.0, events.first { it.kind == RecordKind.HEAVIEST }.value, 1e-9)
    }

    @Test fun topExercisesRankBySets() {
        val w1 = workout("2026-12-01", bench to listOf(set(100.0, 5)), curl to listOf(set(10.0, 10), set(10.0, 10)))
        val w2 = workout("2026-12-02", bench to listOf(set(100.0, 5)))
        val top = topExercises(listOf(w1, w2))
        assertEquals(listOf("Bench", "Curl"), top.map { it.exercise.name })
        assertEquals(2, top.first().sessions)
    }
}
