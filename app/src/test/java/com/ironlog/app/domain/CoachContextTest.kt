package com.ironlog.app.domain

import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.GoalEntity
import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutExerciseWithSets
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.GoalKind
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.WeightUnit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class CoachContextTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.parse("2026-12-16")
    private val bench = ExerciseEntity(id = 1, name = "Bench Press (Barbell)", muscle = MuscleGroup.CHEST, equipment = Equipment.BARBELL)
    private var nextId = 1L

    private fun set(weight: Double, reps: Int) =
        WorkoutSetEntity(id = nextId++, workoutExerciseId = 0, position = (nextId % 100).toInt(), weightKg = weight, reps = reps, done = true)

    private fun millis(date: String) = LocalDate.parse(date).atTime(18, 0).toInstant(zone).toEpochMilli()

    private fun workout(date: String, note: String = "", exercise: ExerciseEntity = bench, vararg sets: WorkoutSetEntity): WorkoutWithExercises {
        val id = nextId++
        val start = millis(date)
        return WorkoutWithExercises(
            WorkoutEntity(id = id, name = "Push day", notes = note, startedAt = start, endedAt = start + 3_600_000),
            listOf(WorkoutExerciseWithSets(WorkoutExerciseEntity(id = nextId++, workoutId = id, exerciseId = exercise.id, position = 0), exercise, sets.toList())),
        )
    }

    private fun threeBenchWorkouts() = listOf(
        workout("2026-11-30", "", bench, set(75.0, 8), set(75.0, 8), set(75.0, 8)),
        workout("2026-12-07", "", bench, set(77.5, 8), set(77.5, 8), set(77.5, 7)),
        workout("2026-12-14", "Felt strong", bench, set(80.0, 8), set(80.0, 8), set(80.0, 8)),
    )

    private fun data(
        workouts: List<WorkoutWithExercises> = emptyList(),
        types: List<MeasurementTypeEntity> = emptyList(),
        values: List<MeasurementEntity> = emptyList(),
        goals: List<GoalProgress> = emptyList(),
    ) = CoachData(workouts, types, values, goals, ranks = emptyList(), routines = emptyList())

    private fun summary(data: CoachData, unit: WeightUnit = WeightUnit.KG, maxChars: Int = 12_000) =
        coachSummary(data, unit, today, zone, maxChars)

    @Test fun emptyDataSaysNoWorkoutsYet() {
        assertTrue(summary(data()).contains("No workouts logged yet."))
    }

    @Test fun headerHasDateUnitAndTotals() {
        val text = summary(data(threeBenchWorkouts()))
        assertTrue(text, text.contains("Today: 2026-12-16"))
        assertTrue(text, text.contains("Weight unit: kg"))
        assertTrue(text, text.contains("Workouts logged: 3"))
    }

    @Test fun topExerciseShowsRecentSetsAndBest1RM() {
        val text = summary(data(threeBenchWorkouts()))
        assertTrue(text, text.contains("Bench Press (Barbell)"))
        assertTrue(text, text.contains("80 kg × 8, 8, 8"))
        assertTrue(text, text.contains(formatDecimal(estimatedOneRepMax(80.0, 8)!!, 1)))
    }

    @Test fun usesPoundsWhenUnitIsLb() {
        val text = summary(data(threeBenchWorkouts()), unit = WeightUnit.LB)
        assertTrue(text, text.contains("Weight unit: lb"))
        assertTrue(text, text.contains("176.4 lb × 8"))
    }

    @Test fun includesNotesGoalsAndBodyWeight() {
        val type = MeasurementTypeEntity(id = 7, name = "Body weight", unit = "kg")
        val goal = GoalProgress(
            goal = GoalEntity(id = 1, kind = GoalKind.WEEKLY_WORKOUTS, target = 3.0, createdAt = 0),
            current = 1.0, fraction = 0.33f, reached = false, daysLeft = null, missed = false,
        )
        val text = summary(
            data(
                threeBenchWorkouts(),
                types = listOf(type),
                values = listOf(MeasurementEntity(id = 1, typeId = 7, value = 79.4, takenAt = millis("2026-12-10"))),
                goals = listOf(goal),
            ),
        )
        assertTrue(text, text.contains("Felt strong"))
        assertTrue(text, text.contains("Workouts per week"))
        assertTrue(text, text.contains("Body weight: 79.4 kg"))
    }

    @Test fun olderWorkoutsCountButAreNotDetailed() {
        val old = workout("2026-07-29", "Old note", bench, set(60.0, 8))
        val text = summary(data(threeBenchWorkouts() + old))
        assertTrue(text, text.contains("Workouts logged: 4"))
        assertFalse(text, text.contains("Old note"))
    }

    @Test fun neverExceedsMaxChars() {
        val workouts = (1..60).map { i ->
            val exercise = ExerciseEntity(id = 100L + i, name = "Exercise number $i", muscle = MuscleGroup.CHEST, equipment = Equipment.MACHINE)
            workout("2026-12-0${1 + i % 9}", "A long note ".repeat(20) + i, exercise, set(50.0 + i, 10), set(50.0 + i, 9))
        }
        val text = summary(data(workouts), maxChars = 2000)
        assertTrue(text.length.toString(), text.length <= 2000)
        assertTrue(text.takeLast(60), text.endsWith("(Summary shortened.)"))
    }

    @Test fun systemTextPutsInstructionsFirst() {
        val text = coachSystemText("X")
        assertTrue(text.startsWith(COACH_INSTRUCTIONS))
        assertTrue(text.endsWith("X"))
    }
}
