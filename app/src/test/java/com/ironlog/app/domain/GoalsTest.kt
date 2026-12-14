package com.ironlog.app.domain

import com.ironlog.app.data.db.GoalEntity
import com.ironlog.app.data.model.GoalKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class GoalsTest {
    private val zone = ZoneOffset.UTC
    private fun at(date: String, hour: Int = 18) = LocalDate.parse(date).atTime(hour, 0).toInstant(zone).toEpochMilli()

    @Test fun progressGainAndLose() {
        assertEquals(0.5f, progressFraction(80.0, 90.0, 100.0), 1e-6f)
        assertEquals(0.5f, progressFraction(90.0, 85.0, 80.0), 1e-6f)
        assertEquals(0f, progressFraction(90.0, 95.0, 80.0), 1e-6f)
        assertEquals(1f, progressFraction(100.0, 100.0, 100.0), 1e-6f)
        assertEquals(1f, progressFraction(80.0, 104.0, 100.0), 1e-6f)
        assertEquals(0f, progressFraction(80.0, null, 100.0), 1e-6f)
    }

    @Test fun startAlreadyPastTarget() {
        val f = progressFraction(79.0, 79.0, 80.0, lower = true)
        assertFalse(f.isNaN())
        assertEquals(1f, f, 1e-6f)
        // Gaining towards a target the start already passed is never NaN either.
        assertEquals(1f, progressFraction(81.0, 81.0, 80.0, lower = false), 1e-6f)
    }

    @Test fun weeklyCountUsesMondayWeeks() {
        // 2026-12-14 is a Monday.
        val points = listOf(at("2026-12-13"), at("2026-12-14", 7), at("2026-12-16"), at("2026-12-21"))
        assertEquals(2, weeklyCount(points, LocalDate.parse("2026-12-17"), zone))
        assertEquals(1, weeklyCount(points, LocalDate.parse("2026-12-13"), zone))
    }

    @Test fun weeklyStreak() {
        val today = LocalDate.parse("2026-12-16") // Wednesday, nothing done this week yet
        val lastWeek = listOf(at("2026-12-08"), at("2026-12-10"))
        val twoAgo = listOf(at("2026-11-30"), at("2026-12-02"), at("2026-12-04"))
        val threeAgo = listOf(at("2026-11-25"))
        val points = lastWeek + twoAgo + threeAgo
        assertEquals(2, weeklyStreak(points, target = 2, today = today, zone = zone))
        // Once this week meets the target it counts too.
        assertEquals(3, weeklyStreak(points + listOf(at("2026-12-14"), at("2026-12-15")), target = 2, today = today, zone = zone))
        assertEquals(0, weeklyStreak(emptyList(), target = 2, today = today, zone = zone))
    }

    @Test fun deadlinePassedAndNotReachedIsMissed() {
        val goal = GoalEntity(kind = GoalKind.MEASUREMENT, measurementTypeId = 1, target = 80.0, startValue = 90.0, deadline = at("2026-12-10"), createdAt = at("2026-11-01"))
        val p = goalProgress(goal, current = 85.0, today = LocalDate.parse("2026-12-14"), zone = zone)
        assertEquals(0.5f, p.fraction, 1e-6f)
        assertFalse(p.reached)
        assertTrue(p.missed)
        assertEquals(-4L, p.daysLeft)

        val reached = goalProgress(goal.copy(achievedAt = at("2026-12-01")), current = 82.0, today = LocalDate.parse("2026-12-14"), zone = zone)
        assertTrue(reached.reached)
        assertFalse(reached.missed)
        assertEquals(1f, reached.fraction, 1e-6f)
    }
}
