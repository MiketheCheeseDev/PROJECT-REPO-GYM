package com.ironlog.app.domain

import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionTest {
    private fun s(weight: Double?, reps: Int?, done: Boolean = true, type: SetType = SetType.NORMAL) =
        WorkoutSetEntity(workoutExerciseId = 1, position = 0, type = type, weightKg = weight, reps = reps, done = done)

    /** A session of sets at one weight, positions in order. */
    private fun session(at: Long, vararg sets: WorkoutSetEntity) =
        SessionSets(at, sets.mapIndexed { i, set -> set.copy(position = i) })

    private fun at(weight: Double, vararg reps: Int) = reps.map { s(weight, it) }.toTypedArray()

    private fun target(
        vararg sessions: SessionSets,
        type: ExerciseType = ExerciseType.WEIGHT_REPS,
        equipment: Equipment = Equipment.BARBELL,
        unit: WeightUnit = WeightUnit.KG,
    ) = progressionTarget(sessions.toList(), type, equipment, unit)

    @Test fun noHistoryNoTarget() {
        assertNull(target())
    }

    @Test fun allSetsHitRepsAddsOneStep() {
        val t = target(session(3, *at(80.0, 8, 8, 8)))!!
        assertEquals(82.5, t.weightKg!!, 1e-9)
        assertEquals(8, t.reps)
        assertEquals(TargetKind.ADD_WEIGHT, t.kind)
        assertTrue(t.reason, t.reason.contains("8 reps"))
    }

    @Test fun repsDroppedKeepsWeight() {
        val t = target(session(3, *at(80.0, 8, 7, 6)))!!
        assertEquals(80.0, t.weightKg!!, 1e-9)
        assertEquals(8, t.reps)
        assertEquals(TargetKind.MATCH_REPS, t.kind)
    }

    @Test fun stalledThreeSessionsDeloads() {
        val t = target(
            session(3, *at(80.0, 8, 7, 6)),
            session(2, *at(80.0, 8, 7, 7)),
            session(1, *at(80.0, 8, 8, 7)),
        )!!
        assertEquals(70.0, t.weightKg!!, 1e-9)
        assertEquals(8, t.reps)
        assertEquals(TargetKind.DELOAD, t.kind)
        assertEquals("Stuck for 3 sessions. Drop the weight and build back up.", t.reason)
    }

    @Test fun twoSessionsNeverDeload() {
        val t = target(session(2, *at(80.0, 8, 7, 6)), session(1, *at(80.0, 8, 7, 7)))!!
        assertEquals(TargetKind.MATCH_REPS, t.kind)
    }

    @Test fun dumbbellStepIsTwoKg() {
        val t = target(session(1, *at(20.0, 10, 10)), equipment = Equipment.DUMBBELL)!!
        assertEquals(22.0, t.weightKg!!, 1e-9)
    }

    @Test fun poundsUseFiveLbSteps() {
        val t = target(session(1, *at(unitToKg(100.0, WeightUnit.LB), 5, 5)), unit = WeightUnit.LB)!!
        assertEquals(unitToKg(105.0, WeightUnit.LB), t.weightKg!!, 1e-6)
    }

    @Test fun warmupsAndUndoneSetsIgnored() {
        val t = target(
            session(1, s(40.0, 10, type = SetType.WARMUP), s(80.0, 8), s(80.0, 8), s(80.0, 5, done = false)),
        )!!
        assertEquals(82.5, t.weightKg!!, 1e-9)
        assertEquals(8, t.reps)
    }

    @Test fun newestSessionWithoutUsableSetsFallsBackToEarlier() {
        val t = target(
            session(2, s(70.0, 8, done = false), s(70.0, 8, done = false)),
            session(1, *at(60.0, 10, 10)),
        )!!
        assertEquals(62.5, t.weightKg!!, 1e-9)
        assertEquals(10, t.reps)
    }

    @Test fun repsOnlyAddsOneRep() {
        val t = target(session(1, s(null, 12), s(null, 10)), type = ExerciseType.REPS_ONLY)!!
        assertNull(t.weightKg)
        assertEquals(13, t.reps)
        assertEquals(TargetKind.ADD_REP, t.kind)
    }

    @Test fun durationHasNoTarget() {
        assertNull(target(session(1, s(null, null)), type = ExerciseType.DURATION))
    }

    @Test fun deloadNeverGoesBelowOneStep() {
        val t = target(
            session(3, *at(2.5, 8, 7, 6)),
            session(2, *at(2.5, 8, 7, 7)),
            session(1, *at(2.5, 8, 8, 7)),
        )!!
        assertEquals(TargetKind.DELOAD, t.kind)
        assertEquals(2.5, t.weightKg!!, 1e-9)
    }
}
