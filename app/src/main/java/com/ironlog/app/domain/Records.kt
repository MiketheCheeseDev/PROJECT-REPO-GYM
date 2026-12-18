package com.ironlog.app.domain

import com.ironlog.app.data.db.HistorySet
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.SetType

enum class RecordKind(val label: String) {
    HEAVIEST("Heaviest weight"),
    ONE_REP_MAX("Best est. 1RM"),
    SET_VOLUME("Best set volume"),
    REPS("Most reps"),
    DURATION("Longest time"),
}

/** Best values over a set of completed working sets (warm-ups are ignored). */
data class ExerciseRecords(
    val heaviestKg: Double? = null,
    val bestOneRepMaxKg: Double? = null,
    val bestSetVolumeKg: Double? = null,
    val mostReps: Int? = null,
    val longestSec: Int? = null,
) {
    val isEmpty: Boolean
        get() = heaviestKg == null && bestOneRepMaxKg == null && bestSetVolumeKg == null &&
            mostReps == null && longestSec == null
}

fun computeRecords(sets: List<WorkoutSetEntity>): ExerciseRecords {
    val working = sets.filter { it.done && it.type != SetType.WARMUP }
    return ExerciseRecords(
        heaviestKg = working.filter { (it.reps ?: 0) > 0 }.mapNotNull { it.weightKg }.filter { it > 0 }.maxOrNull(),
        bestOneRepMaxKg = working.mapNotNull { estimatedOneRepMax(it.weightKg, it.reps) }.maxOrNull(),
        bestSetVolumeKg = working.map { setVolumeKg(it) }.filter { it > 0 }.maxOrNull(),
        mostReps = working.mapNotNull { it.reps }.filter { it > 0 }.maxOrNull(),
        longestSec = working.mapNotNull { it.durationSec }.filter { it > 0 }.maxOrNull(),
    )
}

/** Which record kinds are meaningful for an exercise type. */
fun recordKindsFor(type: ExerciseType): List<RecordKind> = when (type) {
    ExerciseType.WEIGHT_REPS -> listOf(RecordKind.HEAVIEST, RecordKind.ONE_REP_MAX, RecordKind.SET_VOLUME, RecordKind.REPS)
    ExerciseType.REPS_ONLY -> listOf(RecordKind.REPS)
    ExerciseType.DURATION -> listOf(RecordKind.DURATION)
}

fun ExerciseRecords.valueOf(kind: RecordKind): Double? = when (kind) {
    RecordKind.HEAVIEST -> heaviestKg
    RecordKind.ONE_REP_MAX -> bestOneRepMaxKg
    RecordKind.SET_VOLUME -> bestSetVolumeKg
    RecordKind.REPS -> mostReps?.toDouble()
    RecordKind.DURATION -> longestSec?.toDouble()
}

/**
 * Records beaten in a session compared with everything before it.
 * The first session of an exercise sets no records, so a new exercise does not flood the summary.
 */
fun newRecords(type: ExerciseType, before: ExerciseRecords, session: ExerciseRecords): List<RecordKind> {
    if (before.isEmpty) return emptyList()
    return recordKindsFor(type).filter { kind ->
        val now = session.valueOf(kind) ?: return@filter false
        val old = before.valueOf(kind)
        old == null || now > old + 1e-9
    }
}

/** One workout's numbers for an exercise, used for charts and the history list. */
data class SessionStat(
    val workoutId: Long,
    val workoutName: String,
    val startedAt: Long,
    val sets: List<WorkoutSetEntity>,
    val records: ExerciseRecords,
    val volumeKg: Double,
    val totalReps: Int,
)

fun sessionsOf(history: List<HistorySet>): List<SessionStat> =
    history.groupBy { it.workoutId }.map { (workoutId, rows) ->
        val sets = rows.map { it.set }
        SessionStat(
            workoutId = workoutId,
            workoutName = rows.first().workoutName,
            startedAt = rows.first().startedAt,
            sets = sets,
            records = computeRecords(sets),
            volumeKg = sets.sumOf { setVolumeKg(it) },
            totalReps = sets.filter { it.type != SetType.WARMUP }.sumOf { it.reps ?: 0 },
        )
    }.sortedBy { it.startedAt }

/**
 * While training: for each record this session beats, the set that holds it, so the row can show a trophy.
 * The best set of the session holds a record and the first one wins a tie. Like [newRecords], the first
 * session of an exercise holds none.
 */
fun liveRecords(type: ExerciseType, before: ExerciseRecords, sets: List<WorkoutSetEntity>): Map<Long, List<RecordKind>> {
    if (before.isEmpty) return emptyMap()
    val held = linkedMapOf<Long, MutableList<RecordKind>>()
    val perSet = sets.map { it.id to computeRecords(listOf(it)) }
    for (kind in recordKindsFor(type)) {
        val best = perSet.mapNotNull { (id, r) -> r.valueOf(kind)?.let { id to it } }
            .fold(null as Pair<Long, Double>?) { top, next -> if (top == null || next.second > top.second + 1e-9) next else top }
            ?: continue
        val old = before.valueOf(kind)
        if (old == null || best.second > old + 1e-9) held.getOrPut(best.first) { mutableListOf() } += kind
    }
    return held
}
