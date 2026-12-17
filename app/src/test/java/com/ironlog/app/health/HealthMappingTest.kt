package com.ironlog.app.health

import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutExerciseWithSets
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class HealthMappingTest {
    private val start = Instant.parse("2026-12-14T18:00:00Z").toEpochMilli()
    private val end = Instant.parse("2026-12-14T19:05:00Z").toEpochMilli()

    private fun exercise(id: Long, name: String, type: ExerciseType = ExerciseType.WEIGHT_REPS) =
        ExerciseEntity(id = id, name = name, muscle = MuscleGroup.CHEST, equipment = Equipment.BARBELL, type = type)

    private fun entry(id: Long, position: Int, ex: ExerciseEntity, vararg sets: WorkoutSetEntity) = WorkoutExerciseWithSets(
        WorkoutExerciseEntity(id = id, workoutId = 7, exerciseId = ex.id, position = position),
        ex,
        sets.toList(),
    )

    private fun set(position: Int, kg: Double? = null, reps: Int? = null, seconds: Int? = null, done: Boolean = true) =
        WorkoutSetEntity(workoutExerciseId = 0, position = position, weightKg = kg, reps = reps, durationSec = seconds, done = done)

    private fun workout(endedAt: Long? = end, vararg exercises: WorkoutExerciseWithSets) =
        WorkoutWithExercises(WorkoutEntity(id = 7, name = "Push day", startedAt = start, endedAt = endedAt), exercises.toList())

    @Test fun sessionUsesIdNameTimesAndEndAsVersion() {
        val s = sessionFor(workout(), WeightUnit.KG)
        assertEquals("workout-7", s.clientId)
        assertEquals("Push day", s.title)
        assertEquals(Instant.ofEpochMilli(start), s.start)
        assertEquals(Instant.ofEpochMilli(end), s.end)
        assertEquals(end, s.version)
    }

    @Test fun sessionEndingAtStartLastsOneSecond() {
        val s = sessionFor(workout(endedAt = start), WeightUnit.KG)
        assertEquals(Instant.ofEpochMilli(start).plusSeconds(1), s.end)
    }

    @Test fun notesListExercisesWithDoneSets() {
        val w = workout(
            end,
            entry(1, 0, exercise(1, "Bench press"), set(0, 70.0, 10), set(1, 80.0, 8), set(2, 80.0, 6)),
            entry(2, 1, exercise(2, "Dips", ExerciseType.REPS_ONLY), set(0, reps = 12), set(1, reps = 10, done = false)),
            entry(3, 2, exercise(3, "Plank", ExerciseType.DURATION), set(0, seconds = 90)),
            entry(4, 3, exercise(4, "Fly"), set(0, 20.0, 12, done = false)),
        )
        assertEquals(
            "Bench press: 3 sets, best 80 kg × 8\nDips: 1 set, best 12 reps\nPlank: 1 set, best 1:30",
            workoutNotes(w, WeightUnit.KG),
        )
        assertEquals("Bench press: 3 sets, best 176.37 lb × 8", workoutNotes(workout(end, w.exercises.first()), WeightUnit.LB))
    }

    @Test fun weightIsInKg() {
        val w = weightFor(MeasurementEntity(id = 3, typeId = 1, value = 176.37, takenAt = start), WeightUnit.LB, version = 5)
        assertEquals("weight-3", w.clientId)
        assertEquals(80.0, w.kg, 0.01)
        assertEquals(Instant.ofEpochMilli(start), w.time)
        assertEquals(5L, w.version)
    }

    @Test fun weightKeyChangesWithValueOrTime() {
        val m = MeasurementEntity(id = 3, typeId = 1, value = 80.0, takenAt = start)
        assertEquals(weightKey(m), weightKey(m.copy(id = 4)))
        assert(weightKey(m) != weightKey(m.copy(value = 80.5)))
        assert(weightKey(m) != weightKey(m.copy(takenAt = end)))
    }

    @Test fun accessTextNamesWhatIsAllowed() {
        assertEquals("Sends workouts and weight. Reads weight and body fat.", accessText(HealthAccess.entries.toSet()))
        assertEquals(
            "Sends workouts. Not allowed: sending weight, reading weight, reading body fat.",
            accessText(setOf(HealthAccess.WRITE_EXERCISE)),
        )
        assertEquals("Reads body fat. Not allowed: sending workouts, sending weight, reading weight.", accessText(setOf(HealthAccess.READ_BODY_FAT)))
        assertEquals("Nothing allowed yet.", accessText(emptySet()))
    }
}
