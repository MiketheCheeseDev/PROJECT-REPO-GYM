package com.ironlog.app.domain

import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.SetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordsTest {
    private fun set(w: Double?, r: Int?, type: SetType = SetType.NORMAL, sec: Int? = null) =
        WorkoutSetEntity(workoutExerciseId = 1, position = 0, type = type, weightKg = w, reps = r, durationSec = sec, done = true)

    @Test fun recordsIgnoreWarmups() {
        val r = computeRecords(listOf(set(120.0, 1, SetType.WARMUP), set(100.0, 5), set(90.0, 8)))
        assertEquals(100.0, r.heaviestKg!!, 1e-9)
        assertEquals(720.0, r.bestSetVolumeKg!!, 1e-9)
        assertEquals(8, r.mostReps)
        assertEquals(100.0 * (1 + 5 / 30.0), r.bestOneRepMaxKg!!, 1e-9)
    }

    @Test fun firstSessionSetsNoRecords() {
        val session = computeRecords(listOf(set(100.0, 5)))
        assertTrue(newRecords(ExerciseType.WEIGHT_REPS, ExerciseRecords(), session).isEmpty())
    }

    @Test fun beatingHeaviestIsDetected() {
        val before = computeRecords(listOf(set(100.0, 5)))
        val session = computeRecords(listOf(set(102.5, 3)))
        val kinds = newRecords(ExerciseType.WEIGHT_REPS, before, session)
        assertTrue(RecordKind.HEAVIEST in kinds)
        assertTrue(RecordKind.SET_VOLUME !in kinds)
    }

    @Test fun equalValueIsNotARecord() {
        val before = computeRecords(listOf(set(100.0, 5)))
        assertTrue(newRecords(ExerciseType.WEIGHT_REPS, before, before).isEmpty())
    }

    @Test fun durationRecordsForTimedExercises() {
        val before = computeRecords(listOf(set(null, null, sec = 60)))
        val session = computeRecords(listOf(set(null, null, sec = 75)))
        assertEquals(listOf(RecordKind.DURATION), newRecords(ExerciseType.DURATION, before, session))
    }
}
