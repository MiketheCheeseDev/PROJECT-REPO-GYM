package com.ironlog.app.domain

import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.SetType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Time ranges the statistics screen offers. */
enum class StatsPeriod(val label: String, val days: Long?) {
    WEEK("7 days", 7),
    MONTH("30 days", 30),
    QUARTER("3 months", 91),
    YEAR("1 year", 365),
    ALL("All time", null),
    ;

    /** First moment inside the period, counted in whole days including today; null for all time. */
    fun startMillis(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Long? =
        days?.let { today.minusDays(it - 1).atStartOfDay(zone).toInstant().toEpochMilli() }
}

fun List<WorkoutWithExercises>.inPeriod(
    period: StatsPeriod,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<WorkoutWithExercises> {
    val start = period.startMillis(today, zone) ?: return this
    return filter { it.workout.startedAt >= start }
}

/** A set that counts in statistics: ticked off and not a warm-up. */
fun WorkoutSetEntity.isWorkingSet(): Boolean = done && type != SetType.WARMUP

data class PeriodTotals(
    val workouts: Int,
    val sets: Int,
    val reps: Int,
    val volumeKg: Double,
    val millis: Long,
) {
    val averageMillis: Long get() = if (workouts == 0) 0 else millis / workouts
}

fun periodTotals(workouts: List<WorkoutWithExercises>): PeriodTotals {
    val sets = workouts.flatMap { w -> w.exercises.flatMap { e -> e.sets.filter { it.isWorkingSet() } } }
    return PeriodTotals(
        workouts = workouts.size,
        sets = sets.size,
        reps = sets.sumOf { it.reps ?: 0 },
        volumeKg = workouts.sumOf { workoutVolumeKg(it) },
        millis = workouts.sumOf { ((it.workout.endedAt ?: it.workout.startedAt) - it.workout.startedAt).coerceAtLeast(0) },
    )
}

/**
 * Working sets per muscle: each set counts 1 for the exercise's main muscle and 0.5 for each of
 * its secondary muscles. Muscles with no sets are left out.
 */
fun muscleSets(workouts: List<WorkoutWithExercises>): Map<MuscleGroup, Double> {
    val result = mutableMapOf<MuscleGroup, Double>()
    workouts.forEach { w ->
        w.exercises.forEach { e ->
            val n = e.sets.count { it.isWorkingSet() }
            if (n == 0) return@forEach
            result.merge(e.exercise.muscle, n.toDouble(), Double::plus)
            e.exercise.secondaryMuscles.filter { it != e.exercise.muscle }.distinct().forEach { m ->
                result.merge(m, n * 0.5, Double::plus)
            }
        }
    }
    return result
}

/**
 * For each muscle, the exercises that trained it with their working sets, counted the same way as
 * [muscleSets] (main muscle 1, secondary 0.5), most first.
 */
fun muscleExercises(workouts: List<WorkoutWithExercises>): Map<MuscleGroup, List<Pair<ExerciseEntity, Double>>> {
    val sets = mutableMapOf<MuscleGroup, MutableMap<Long, Double>>()
    val exercises = mutableMapOf<Long, ExerciseEntity>()
    workouts.forEach { w ->
        w.exercises.forEach { e ->
            val n = e.sets.count { it.isWorkingSet() }
            if (n == 0) return@forEach
            exercises[e.exercise.id] = e.exercise
            sets.getOrPut(e.exercise.muscle) { mutableMapOf() }.merge(e.exercise.id, n.toDouble(), Double::plus)
            e.exercise.secondaryMuscles.filter { it != e.exercise.muscle }.distinct().forEach { m ->
                sets.getOrPut(m) { mutableMapOf() }.merge(e.exercise.id, n * 0.5, Double::plus)
            }
        }
    }
    return sets.mapValues { (_, byId) ->
        byId.entries
            .sortedWith(compareByDescending<Map.Entry<Long, Double>> { it.value }.thenBy { exercises.getValue(it.key).name })
            .map { exercises.getValue(it.key) to it.value }
    }
}

data class ExerciseUsage(val exercise: ExerciseEntity, val sets: Int, val sessions: Int)

/** Exercises with the most working sets, then the most sessions. */
fun topExercises(workouts: List<WorkoutWithExercises>, limit: Int = 5): List<ExerciseUsage> =
    workouts
        .flatMap { w -> w.exercises.map { w.workout.id to it } }
        .groupBy { (_, e) -> e.exercise.id }
        .mapNotNull { (_, rows) ->
            val sets = rows.sumOf { (_, e) -> e.sets.count { it.isWorkingSet() } }
            if (sets == 0) null else ExerciseUsage(rows.first().second.exercise, sets, rows.map { it.first }.distinct().size)
        }
        .sortedWith(compareByDescending<ExerciseUsage> { it.sets }.thenByDescending { it.sessions }.thenBy { it.exercise.name })
        .take(limit)

/** A record beaten in a workout, with the new value (kg, reps or seconds, by [kind]). */
data class RecordEvent(
    val exercise: ExerciseEntity,
    val kind: RecordKind,
    val value: Double,
    val at: Long,
    val workoutId: Long,
)

/**
 * Every record beaten across [workouts], oldest first, with the same rules as the workout
 * summary: each workout is compared with everything before it, and an exercise's first session
 * sets no records.
 */
fun recordEvents(workouts: List<WorkoutWithExercises>): List<RecordEvent> {
    val best = mutableMapOf<Long, ExerciseRecords>()
    val events = mutableListOf<RecordEvent>()
    workouts.filter { it.workout.endedAt != null }.sortedBy { it.workout.startedAt }.forEach { w ->
        w.exercises.groupBy { it.exercise.id }.forEach { (exerciseId, rows) ->
            val exercise = rows.first().exercise
            val session = computeRecords(rows.flatMap { it.sets })
            if (session.isEmpty) return@forEach
            val before = best[exerciseId] ?: ExerciseRecords()
            newRecords(exercise.type, before, session).forEach { kind ->
                events += RecordEvent(exercise, kind, session.valueOf(kind)!!, w.workout.startedAt, w.workout.id)
            }
            best[exerciseId] = before.merge(session)
        }
    }
    return events
}

private fun maxOfNullable(a: Double?, b: Double?): Double? = if (a == null) b else if (b == null) a else maxOf(a, b)
private fun maxOfNullable(a: Int?, b: Int?): Int? = if (a == null) b else if (b == null) a else maxOf(a, b)

fun ExerciseRecords.merge(other: ExerciseRecords) = ExerciseRecords(
    heaviestKg = maxOfNullable(heaviestKg, other.heaviestKg),
    bestOneRepMaxKg = maxOfNullable(bestOneRepMaxKg, other.bestOneRepMaxKg),
    bestSetVolumeKg = maxOfNullable(bestSetVolumeKg, other.bestSetVolumeKg),
    mostReps = maxOfNullable(mostReps, other.mostReps),
    longestSec = maxOfNullable(longestSec, other.longestSec),
)

fun workoutDate(startedAt: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(startedAt).atZone(zone).toLocalDate()

/** Finished workouts grouped by the day they started. */
fun workoutsByDay(workouts: List<WorkoutWithExercises>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, List<WorkoutWithExercises>> =
    workouts.groupBy { workoutDate(it.workout.startedAt, zone) }
