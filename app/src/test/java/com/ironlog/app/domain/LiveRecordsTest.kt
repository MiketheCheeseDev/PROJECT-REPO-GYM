package com.ironlog.app.domain

import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.db.WorkoutSetEntity
import org.junit.Assert.assertEquals
import org.junit.Test

/** While training, the set that beats a record shows a trophy, like Hevy. */
class LiveRecordsTest {
    private var nextId = 1L
    private fun set(kg: Double, reps: Int, done: Boolean = true, type: SetType = SetType.NORMAL) =
        WorkoutSetEntity(id = nextId++, workoutExerciseId = 1, position = nextId.toInt(), type = type, weightKg = kg, reps = reps, done = done)

    private val before = ExerciseRecords(heaviestKg = 100.0, bestOneRepMaxKg = 120.0, bestSetVolumeKg = 900.0, mostReps = 12)

    @Test fun theFirstSessionOfAnExerciseHoldsNoRecords() =
        assertEquals(emptyMap<Long, List<RecordKind>>(), liveRecords(ExerciseType.WEIGHT_REPS, ExerciseRecords(), listOf(set(60.0, 5))))

    @Test fun aHeavierSetHoldsTheHeaviestWeight() {
        val light = set(80.0, 5)
        val heavy = set(102.5, 1)
        assertEquals(mapOf(heavy.id to listOf(RecordKind.HEAVIEST)), liveRecords(ExerciseType.WEIGHT_REPS, before, listOf(light, heavy)))
    }

    @Test fun onlyTheBestSetHoldsARecordAndTheFirstWinsATie() {
        val a = set(105.0, 1)
        val b = set(110.0, 1)
        val c = set(110.0, 1)
        assertEquals(mapOf(b.id to listOf(RecordKind.HEAVIEST)), liveRecords(ExerciseType.WEIGHT_REPS, before, listOf(a, b, c)))
    }

    @Test fun oneSetCanHoldSeveralRecords() {
        val big = set(100.0, 13) // 1300 kg volume, 13 reps, 143 kg est. 1RM
        assertEquals(
            mapOf(big.id to listOf(RecordKind.ONE_REP_MAX, RecordKind.SET_VOLUME, RecordKind.REPS)),
            liveRecords(ExerciseType.WEIGHT_REPS, before, listOf(big)),
        )
    }

    @Test fun warmUpsAndUnfinishedSetsHoldNothing() = assertEquals(
        emptyMap<Long, List<RecordKind>>(),
        liveRecords(ExerciseType.WEIGHT_REPS, before, listOf(set(120.0, 3, type = SetType.WARMUP), set(130.0, 3, done = false))),
    )
}
