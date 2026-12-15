package com.ironlog.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class StatsTest {
    private val zone = ZoneOffset.UTC
    private fun at(date: String) = WorkoutPoint(LocalDate.parse(date).atTime(10, 0).toInstant(zone).toEpochMilli(), 1000.0)

    // 2026-12-14 is a Monday.
    private val today = LocalDate.parse("2026-12-16")

    @Test fun weeklyCountsIncludeEmptyWeeks() {
        val points = listOf(at("2026-12-14"), at("2026-12-15"), at("2026-12-01"))
        val weeks = weeklyCounts(points, 4, today, zone)
        assertEquals(listOf(0, 1, 0, 2), weeks.map { it.workouts })
        assertEquals(LocalDate.parse("2026-12-14"), weeks.last().weekStart)
        assertEquals(2000.0, weeks.last().volumeKg, 1e-9)
    }

    @Test fun streakCountsConsecutiveWeeks() {
        val points = listOf(at("2026-12-14"), at("2026-12-08"), at("2026-12-01"), at("2026-11-17"))
        assertEquals(3, weekStreak(points, today, zone))
    }

    @Test fun emptyCurrentWeekDoesNotBreakStreak() {
        val points = listOf(at("2026-12-08"), at("2026-12-01"))
        assertEquals(2, weekStreak(points, today, zone))
    }

    @Test fun noWorkoutsNoStreak() {
        assertEquals(0, weekStreak(emptyList(), today, zone))
    }
    @Test fun thisWeekHasSevenDaysFromMondayWithTodayAndFutureMarked() {
        val week = thisWeek(emptyList(), today, zone)
        assertEquals(7, week.days.size)
        assertEquals(LocalDate.parse("2026-12-14"), week.days.first().date)
        assertEquals(LocalDate.parse("2026-12-20"), week.days.last().date)
        assertEquals(listOf(false, false, true, false, false, false, false), week.days.map { it.isToday })
        assertEquals(listOf(false, false, false, true, true, true, true), week.days.map { it.isFuture })
        assertEquals(0, week.workouts)
    }

    @Test fun thisWeekMarksTrainedDaysAndCountsEveryWorkoutInTheWeek() {
        val starts = listOf(at("2026-12-14"), at("2026-12-14"), at("2026-12-16"), at("2026-12-13"), at("2026-12-21"))
            .map { it.startedAt }
        val week = thisWeek(starts, today, zone)
        assertEquals(listOf(true, false, true, false, false, false, false), week.days.map { it.trained })
        assertEquals(3, week.workouts)
    }

    @Test fun thisWeekUsesTheLocalDayOfTheWorkout() {
        // 23:30 UTC on Tuesday is already Wednesday in UTC+2.
        val late = LocalDate.parse("2026-12-15").atTime(23, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        val week = thisWeek(listOf(late), today, ZoneOffset.ofHours(2))
        assertEquals(listOf(false, false, true, false, false, false, false), week.days.map { it.trained })
    }
}
