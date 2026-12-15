package com.ironlog.app.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class WeekCount(val weekStart: LocalDate, val workouts: Int, val volumeKg: Double, val millis: Long = 0)

data class WorkoutPoint(val startedAt: Long, val volumeKg: Double, val millis: Long = 0)

private fun weekStartOf(date: LocalDate, firstDay: DayOfWeek): LocalDate =
    date.with(TemporalAdjusters.previousOrSame(firstDay))

/** Workouts, volume and time per week for the last [weeks] weeks, oldest first, including empty weeks. */
fun weeklyCounts(
    points: List<WorkoutPoint>,
    weeks: Int,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    firstDay: DayOfWeek = DayOfWeek.MONDAY,
): List<WeekCount> {
    val currentStart = weekStartOf(today, firstDay)
    val starts = (weeks - 1 downTo 0).map { currentStart.minusWeeks(it.toLong()) }
    val grouped = points.groupBy { weekStartOf(Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate(), firstDay) }
    return starts.map { start ->
        val inWeek = grouped[start].orEmpty()
        WeekCount(start, inWeek.size, inWeek.sumOf { it.volumeKg }, inWeek.sumOf { it.millis })
    }
}

/**
 * Number of weeks in a row with at least one workout, counting back from this week.
 * An empty current week does not break the streak (the week is not over yet).
 */
fun weekStreak(
    points: List<WorkoutPoint>,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    firstDay: DayOfWeek = DayOfWeek.MONDAY,
): Int {
    val weeksWithWorkouts = points
        .map { weekStartOf(Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate(), firstDay) }
        .toSet()
    var week = weekStartOf(today, firstDay)
    if (week !in weeksWithWorkouts) week = week.minusWeeks(1)
    var streak = 0
    while (week in weeksWithWorkouts) {
        streak++
        week = week.minusWeeks(1)
    }
    return streak
}

data class WeekDay(val date: LocalDate, val trained: Boolean, val isToday: Boolean, val isFuture: Boolean)

data class ThisWeek(val days: List<WeekDay>, val workouts: Int)

/** The seven days of the week that holds [today], first day first, and how many workouts it has so far. */
fun thisWeek(
    starts: List<Long>,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    firstDay: DayOfWeek = DayOfWeek.MONDAY,
): ThisWeek {
    val first = weekStartOf(today, firstDay)
    val dates = (0L..6L).map { first.plusDays(it) }
    val inWeek = starts.map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.filter { it in dates }
    val trained = inWeek.toSet()
    val days = dates.map { WeekDay(it, it in trained, it == today, it.isAfter(today)) }
    return ThisWeek(days, inWeek.size)
}
