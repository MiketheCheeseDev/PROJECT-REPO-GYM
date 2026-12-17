package com.ironlog.app.widget

import com.ironlog.app.AppContainer
import com.ironlog.app.data.db.RoutineEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.domain.ThisWeek
import com.ironlog.app.domain.thisWeek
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
