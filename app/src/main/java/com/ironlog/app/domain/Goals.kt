package com.ironlog.app.domain

import com.ironlog.app.data.db.GoalEntity
import com.ironlog.app.data.model.GoalKind
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Where a goal stands. [current] is this week's workouts, the best lift so far or the latest
 * measurement. [subject] names the exercise or measurement and [unit] is the measurement's unit.
 * [streak] counts weeks in a row that met a weekly goal.
 */
data class GoalProgress(
    val goal: GoalEntity,
    val current: Double?,
    val fraction: Float,
    val reached: Boolean,
    val daysLeft: Long?,
    val missed: Boolean,
    val subject: String = "",
    val unit: String = "",
    val streak: Int = 0,
)

/**
 * Share of the way from [start] to [target] that [current] has covered, 0..1. The direction is
 * down when [lower] (losing weight or waist), else up. Reaching or passing the target is 1, even
 * when the start was already there, so this never divides by zero.
 */
fun progressFraction(start: Double, current: Double?, target: Double, lower: Boolean = target < start): Float {
    if (current == null) return 0f
    val reached = if (lower) current <= target else current >= target
    if (reached) return 1f
    val span = if (lower) start - target else target - start
    if (span <= 0) return 0f
    val done = if (lower) start - current else current - start
    return (done / span).coerceIn(0.0, 1.0).toFloat()
}

private fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

private fun dateOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

/** Workouts started in the Monday-to-Sunday week that holds [today]. */
fun weeklyCount(points: List<Long>, today: LocalDate, zone: ZoneId): Int {
    val monday = mondayOf(today)
    return points.count { mondayOf(dateOf(it, zone)) == monday }
}

/**
 * Weeks in a row, up to now, with at least [target] workouts. The current week counts once it meets
 * the target; while it is still short it does not break the streak.
 */
fun weeklyStreak(points: List<Long>, target: Int, today: LocalDate, zone: ZoneId): Int {
    if (target <= 0) return 0
    val perWeek = points.groupingBy { mondayOf(dateOf(it, zone)) }.eachCount()
    var week = mondayOf(today)
    var streak = 0
    if ((perWeek[week] ?: 0) >= target) streak++
    week = week.minusWeeks(1)
    while ((perWeek[week] ?: 0) >= target) {
        streak++
        week = week.minusWeeks(1)
    }
    return streak
}

/** Progress of [goal] given its [current] value. Lift goals always go up. */
fun goalProgress(
    goal: GoalEntity,
    current: Double?,
    today: LocalDate,
    zone: ZoneId,
    subject: String = "",
    unit: String = "",
    streak: Int = 0,
): GoalProgress {
    val fraction = when {
        goal.achievedAt != null -> 1f
        goal.kind == GoalKind.WEEKLY_WORKOUTS -> progressFraction(0.0, current ?: 0.0, goal.target, lower = false)
        goal.kind == GoalKind.LIFT -> progressFraction(goal.startValue, current, goal.target, lower = false)
        else -> progressFraction(goal.startValue, current, goal.target)
    }
    val reached = fraction >= 1f
    val daysLeft = goal.deadline?.let { ChronoUnit.DAYS.between(today, dateOf(it, zone)) }
    val missed = goal.kind != GoalKind.WEEKLY_WORKOUTS && !reached && daysLeft != null && daysLeft < 0
    return GoalProgress(goal, current, fraction, reached, daysLeft, missed, subject, unit, streak)
}
