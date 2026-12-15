package com.ironlog.app.domain

import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.WeightUnit
import kotlin.math.floor

/** The sets one exercise got in one finished workout. */
data class SessionSets(val startedAt: Long, val sets: List<WorkoutSetEntity>)

enum class TargetKind { ADD_WEIGHT, MATCH_REPS, DELOAD, ADD_REP }

/** What to aim for today: [weightKg] (null for reps-only) for [reps] on every working set. */
data class ProgressionTarget(val weightKg: Double?, val reps: Int, val kind: TargetKind, val reason: String)

/** Smallest jump worth making, in the user's unit: 2.5 kg (2 kg for dumbbells and kettlebells) or 5 lb. */
fun weightStep(equipment: Equipment, unit: WeightUnit): Double = when {
    unit == WeightUnit.LB -> 5.0
    equipment == Equipment.DUMBBELL || equipment == Equipment.KETTLEBELL -> 2.0
    else -> 2.5
}

private const val DeloadFactor = 0.9
private const val StallSessions = 3
private const val Slack = 1e-9

/**
 * Today's target from the last sessions of an exercise, newest first. Only working sets count (done,
 * not warm-up, with reps, and a weight for weight-and-reps exercises); sessions without one are
 * skipped. Rules, in order: three sessions stuck at the same top weight with the newest dropping
 * reps deload by about 10%; every set at the top weight matching the first set's reps adds one
 * step; otherwise keep the weight and match the first set's reps. Reps-only exercises add one rep
 * to the best set. Duration exercises get no target.
 */
fun progressionTarget(
    sessions: List<SessionSets>,
    type: ExerciseType,
    equipment: Equipment,
    unit: WeightUnit,
): ProgressionTarget? {
    if (type == ExerciseType.DURATION) return null
    val usable = sessions
        .map { session -> session.sets.filter { it.isUsable(type) }.sortedBy { it.position } }
        .filter { it.isNotEmpty() }
    val newest = usable.firstOrNull() ?: return null

    if (type == ExerciseType.REPS_ONLY) {
        return ProgressionTarget(null, newest.maxOf { it.reps!! } + 1, TargetKind.ADD_REP, "Beat your best set by one rep.")
    }

    val top = newest.maxOf { it.weightKg!! }
    val atTop = newest.filter { nearlyEqual(it.weightKg, top) }
    val firstReps = atTop.first().reps!!
    val step = weightStep(equipment, unit)
    val topInUnit = kgToUnit(top, unit)

    if (isStalled(usable, top, atTop, firstReps)) {
        val lighter = maxOf(step, floor(topInUnit * DeloadFactor / step + Slack) * step)
        return ProgressionTarget(
            unitToKg(lighter, unit), firstReps, TargetKind.DELOAD,
            "Stuck for 3 sessions. Drop the weight and build back up.",
        )
    }
    if (atTop.all { it.reps!! >= firstReps }) {
        // Next point on the step grid above today's top weight: 80 → 82.5 kg, 176.4 → 180 lb.
        val heavier = floor(topInUnit / step + Slack) * step + step
        return ProgressionTarget(unitToKg(heavier, unit), firstReps, TargetKind.ADD_WEIGHT, "All sets hit $firstReps reps last time.")
    }
    return ProgressionTarget(top, firstReps, TargetKind.MATCH_REPS, "Match $firstReps reps on every set, then add weight.")
}

private fun WorkoutSetEntity.isUsable(type: ExerciseType): Boolean {
    if (!isWorkingSet() || (reps ?: 0) <= 0) return false
    return type != ExerciseType.WEIGHT_REPS || (weightKg ?: 0.0) > 0.0
}

/** Same top weight in the last three sessions, total reps there not up, and the newest dropped reps. */
private fun isStalled(usable: List<List<WorkoutSetEntity>>, top: Double, atTop: List<WorkoutSetEntity>, firstReps: Int): Boolean {
    if (usable.size < StallSessions) return false
    val recent = usable.take(StallSessions)
    if (!recent.all { session -> nearlyEqual(session.maxOf { it.weightKg!! }, top) }) return false
    val totals = recent.map { session -> session.filter { nearlyEqual(it.weightKg, top) }.sumOf { it.reps!! } }
    return totals.first() <= totals.last() && atTop.any { it.reps!! < firstReps }
}
