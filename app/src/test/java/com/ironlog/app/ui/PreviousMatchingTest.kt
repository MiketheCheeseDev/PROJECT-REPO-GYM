package com.ironlog.app.ui

import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.model.SetType
import com.ironlog.app.ui.workout.hintsFor
import com.ironlog.app.ui.workout.matchPrevious
import com.ironlog.app.ui.workout.parseDurationInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreviousMatchingTest {
    private fun s(type: SetType = SetType.NORMAL, w: Double? = null, r: Int? = null) =
        WorkoutSetEntity(workoutExerciseId = 1, position = 0, type = type, weightKg = w, reps = r)

    @Test fun warmupsMatchWarmupsAndWorkingSetsMatchWorkingSets() {
        val previous = listOf(s(w = 80.0, r = 8), s(w = 80.0, r = 7))
        val now = listOf(s(SetType.WARMUP), s(), s(), s())
        val matched = matchPrevious(now, previous)
        assertNull(matched[0])
        assertEquals(8, matched[1]?.reps)
        assertEquals(7, matched[2]?.reps)
        assertNull(matched[3])
    }

    @Test fun hintFallsBackToSetAbove() {
        val sets = listOf(s(w = 60.0, r = 10), s())
        val hints = hintsFor(sets, matchPrevious(sets, emptyList()))
        assertEquals(60.0, hints[1]?.weightKg)
        assertEquals(10, hints[1]?.reps)
    }

    @Test fun durationInputAcceptsSeveralForms() {
        assertEquals(90, parseDurationInput("90"))
        assertEquals(90, parseDurationInput("1:30"))
        assertEquals(90, parseDurationInput("1.30"))
        assertEquals(90, parseDurationInput("1,30"))
    }
}
