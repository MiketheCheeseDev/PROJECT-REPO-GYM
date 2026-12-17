package com.ironlog.app.widget

import com.ironlog.app.data.db.RoutineEntity
import com.ironlog.app.data.db.WorkoutEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WidgetSnapshotTest {
    @Test fun nextIsFirstWhenNothingUsed() = assertEquals(5L, nextRoutineId(listOf(5, 6, 7), null))
    @Test fun nextFollowsLastUsed() = assertEquals(7L, nextRoutineId(listOf(5, 6, 7), 6))
    @Test fun nextWrapsAround() = assertEquals(5L, nextRoutineId(listOf(5, 6, 7), 7))
    @Test fun nextFallsBackWhenLastWasDeleted() = assertEquals(5L, nextRoutineId(listOf(5, 6), 9))
    @Test fun noRoutinesNoNext() = assertNull(nextRoutineId(emptyList(), 3))

    @Test fun countText() {
        assertEquals("3 of 4", weekCountText(3, 4))
        assertEquals("1 workout", weekCountText(1, null))
        assertEquals("0 workouts", weekCountText(0, null))
    }

    private val monday = LocalDate.of(2026, 12, 14)
    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test fun twoWorkoutsOnADayCountTwiceDotOnce() {
        val s = widgetSnapshot(
            starts = listOf(at(monday, 7), at(monday, 18)),
            goal = null, running = null, routines = emptyList(), lastUsed = null,
            today = monday.plusDays(2), zone = ZoneOffset.UTC,
        )
        assertEquals(2, s.week.workouts)
        assertEquals(1, s.week.days.count { it.trained })
    }

    @Test fun snapshotPicksNextByLastUsedAndShowsRunning() {
        val a = RoutineEntity(id = 1, name = "A", position = 0)
        val b = RoutineEntity(id = 2, name = "B", position = 1)
        val running = WorkoutEntity(id = 9, name = "Now", startedAt = at(monday, 18))
        val s = widgetSnapshot(
            starts = emptyList(), goal = 4, running = running, routines = listOf(a, b), lastUsed = 1,
            today = monday, zone = ZoneOffset.UTC,
        )
        assertEquals(NextRoutine(2, "B"), s.next)
        assertEquals(running.startedAt, s.runningSince)
        assertEquals(4, s.goal)
    }

    @Test fun launchRequestsRoundTrip() {
        assertEquals(LaunchRequest.StartRoutine(12), LaunchRequest.parse(LaunchRequest.StartRoutine(12).encode()))
        assertEquals(LaunchRequest.OpenRunning, LaunchRequest.parse(LaunchRequest.OpenRunning.encode()))
        assertEquals(LaunchRequest.QuickStart, LaunchRequest.parse(LaunchRequest.QuickStart.encode()))
        assertNull(LaunchRequest.parse("start:x"))
        assertNull(LaunchRequest.parse("junk"))
        assertNull(LaunchRequest.parse(null))
    }
}
