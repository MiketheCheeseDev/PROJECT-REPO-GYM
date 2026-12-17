package com.ironlog.app.widget

import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.RoutineEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.domain.ThisWeek
import com.ironlog.app.domain.WorkoutPoint
import com.ironlog.app.domain.thisWeek
import com.ironlog.app.domain.weeklyCounts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Everything the home screen widget shows. */
data class WidgetSnapshot(
    val week: ThisWeek,
    /** The weekly workout goal, when one is set. */
    val goal: Int?,
    /** Start time of the running workout, or null. */
    val runningSince: Long?,
    val next: NextRoutine?,
    /** Weeks in a row that met the weekly goal; 0 without a goal. */
    val streak: Int = 0,
)

data class NextRoutine(val id: Long, val name: String)

/**
 * The routine after the one the latest finished workout used, in list order, wrapping around.
 * The first routine when none was used yet or that routine is gone; null without routines.
 */
fun nextRoutineId(routineIds: List<Long>, lastUsed: Long?): Long? {
    if (routineIds.isEmpty()) return null
    val index = routineIds.indexOf(lastUsed)
    return if (index < 0) routineIds.first() else routineIds[(index + 1) % routineIds.size]
}

/** How far back a goal streak is counted. */
private const val StreakWeeks = 260

/**
 * Weeks in a row, counting back from this week, whose workout count met [goal]. [weekCounts] runs
 * oldest first with this week last; this week counts only once it met the goal, and does not break
 * the streak before. No goal: 0.
 */
fun goalStreak(weekCounts: List<Int>, goal: Int?): Int {
    if (goal == null || goal <= 0) return 0
    val weeks = if (weekCounts.lastOrNull()?.let { it < goal } == true) weekCounts.dropLast(1) else weekCounts
    return weeks.asReversed().takeWhile { it >= goal }.size
}

/** "3 weeks in a row". */
fun streakText(weeks: Int): String = if (weeks == 1) "1 week in a row" else "$weeks weeks in a row"

/** "3 of 4" with a weekly goal, else "3 workouts". */
fun weekCountText(workouts: Int, goal: Int?): String = when {
    goal != null -> "$workouts of $goal"
    workouts == 1 -> "1 workout"
    else -> "$workouts workouts"
}

fun widgetSnapshot(
    starts: List<Long>,
    goal: Int?,
    running: WorkoutEntity?,
    routines: List<RoutineEntity>,
    lastUsed: Long?,
    today: LocalDate,
    zone: ZoneId,
): WidgetSnapshot {
    val nextId = nextRoutineId(routines.map { it.id }, lastUsed)
    return WidgetSnapshot(
        week = thisWeek(starts, today, zone),
        goal = goal,
        runningSince = running?.startedAt,
        next = routines.firstOrNull { it.id == nextId }?.let { NextRoutine(it.id, it.name) },
        streak = if (goal == null) 0 else goalStreak(weeklyCounts(starts.map { WorkoutPoint(it, 0.0) }, StreakWeeks, today, zone).map { it.workouts }, goal),
    )
}

/** The widget's snapshot, new whenever the data behind it changes. */
fun widgetSnapshots(
    c: AppContainer,
    clock: () -> Long = System::currentTimeMillis,
    zone: ZoneId = ZoneId.systemDefault(),
): Flow<WidgetSnapshot> = combine(
    c.workouts.observeFinishedStarts(),
    c.goals.observeWeeklyTarget(),
    c.workouts.observeActive(),
    c.routines.observeAll().map { list -> list.map { it.routine } },
    c.workouts.observeLastRoutineId(),
) { starts, goal, running, routines, lastUsed ->
    val today = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()
    widgetSnapshot(starts, goal, running, routines, lastUsed, today, zone)
}
