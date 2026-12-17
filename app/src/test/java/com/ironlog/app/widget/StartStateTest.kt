package com.ironlog.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartStateTest {
    private val routines = listOf(NextRoutine(1, "Push day"), NextRoutine(2, "Pull day"))

    @Test fun fixedRoutineDeletedFallsBack() {
        val state = startState(RoutineChoice.Fixed(99), routines, lastUsed = 1, runningSince = null)
        assertEquals(NextRoutine(2, "Pull day"), state.routine)
        assertTrue(state.missingChoice)
        assertFalse(state.empty)
    }

    @Test fun fixedRoutineStarts() {
        val state = startState(RoutineChoice.Fixed(1), routines, lastUsed = 1, runningSince = null)
        assertEquals(NextRoutine(1, "Push day"), state.routine)
        assertFalse(state.missingChoice)
    }

    @Test fun nextFollowsTheLastUsed() {
        assertEquals(NextRoutine(1, "Push day"), startState(RoutineChoice.Next, routines, lastUsed = 2, runningSince = null).routine)
    }

    @Test fun runningWins() {
        listOf(RoutineChoice.Next, RoutineChoice.Empty, RoutineChoice.Fixed(1)).forEach { choice ->
            assertEquals(500L, startState(choice, routines, lastUsed = null, runningSince = 500L).runningSince)
        }
    }

    @Test fun emptyChoice() {
        val state = startState(RoutineChoice.Empty, routines, lastUsed = null, runningSince = null)
        assertTrue(state.empty)
        assertNull(state.routine)
        assertFalse(state.missingChoice)
    }

    @Test fun noRoutinesStartsEmpty() {
        val state = startState(RoutineChoice.Next, emptyList(), lastUsed = null, runningSince = null)
        assertTrue(state.empty)
        assertNull(state.routine)
    }
}
