package com.ironlog.app.health

import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.WorkoutExerciseWithSets
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.formatSeconds
import com.ironlog.app.domain.formatWeight
import com.ironlog.app.domain.unitToKg
import java.time.Instant

/** Health Connect keeps notes short; a long workout is cut here. */
private const val MAX_NOTES = 1_000

fun workoutClientId(workoutId: Long) = "workout-$workoutId"

fun weightClientId(measurementId: Long) = "weight-$measurementId"

/** A finished workout as a session. A session must end after it starts, so an instant one lasts a second. */
fun sessionFor(w: WorkoutWithExercises, unit: WeightUnit): SessionOut {
    val start = Instant.ofEpochMilli(w.workout.startedAt)
    val endedAt = w.workout.endedAt ?: w.workout.startedAt
    val end = Instant.ofEpochMilli(endedAt).let { if (it.isAfter(start)) it else start.plusSeconds(1) }
    return SessionOut(
        clientId = workoutClientId(w.workout.id),
        start = start,
        end = end,
        title = w.workout.name,
        notes = workoutNotes(w, unit),
        version = endedAt,
    )
}

/** One line per exercise with done sets: "Bench press: 3 sets, best 80 kg × 8". */
fun workoutNotes(w: WorkoutWithExercises, unit: WeightUnit): String =
    w.orderedExercises.mapNotNull { exerciseLine(it, unit) }.joinToString("\n").take(MAX_NOTES)

private fun exerciseLine(e: WorkoutExerciseWithSets, unit: WeightUnit): String? {
    val done = e.orderedSets.filter { it.done }
    if (done.isEmpty()) return null
    val count = if (done.size == 1) "1 set" else "${done.size} sets"
    val weighted = done.filter { it.weightKg != null }
    val best = when {
        e.exercise.type == ExerciseType.DURATION ->
            done.mapNotNull { it.durationSec }.maxOrNull()?.let(::formatSeconds)
        e.exercise.type == ExerciseType.WEIGHT_REPS && weighted.isNotEmpty() ->
            weighted.maxWith(compareBy({ it.weightKg }, { it.reps ?: 0 })).let { s ->
                formatWeight(s.weightKg!!, unit) + (s.reps?.let { " × $it" } ?: "")
            }
        else -> done.mapNotNull { it.reps }.maxOrNull()?.let { "$it reps" }
    }
    return "${e.exercise.name}: $count" + (best?.let { ", best $it" } ?: "")
}

/** A body weight entry, stored in [unit], as a weight in kg. */
fun weightFor(m: MeasurementEntity, unit: WeightUnit, version: Long) = WeightOut(
    clientId = weightClientId(m.id),
    time = Instant.ofEpochMilli(m.takenAt),
    kg = unitToKg(m.value, unit),
    version = version,
)

/** Changes when the entry's value or time is edited, so the edit is sent again. */
fun weightKey(m: MeasurementEntity): String = "${m.takenAt}:${m.value}"

private val sends = listOf(HealthAccess.WRITE_EXERCISE to "workouts", HealthAccess.WRITE_WEIGHT to "weight")
private val reads = listOf(HealthAccess.READ_WEIGHT to "weight", HealthAccess.READ_BODY_FAT to "body fat")

/** "Sends workouts and weight. Reads weight and body fat." with what is missing after it. */
fun accessText(granted: Set<HealthAccess>): String {
    if (granted.isEmpty()) return "Nothing allowed yet."
    val parts = buildList {
        sends.filter { it.first in granted }.map { it.second }.takeIf { it.isNotEmpty() }?.let { add("Sends ${and(it)}.") }
        reads.filter { it.first in granted }.map { it.second }.takeIf { it.isNotEmpty() }?.let { add("Reads ${and(it)}.") }
        val missing = sends.filter { it.first !in granted }.map { "sending ${it.second}" } +
            reads.filter { it.first !in granted }.map { "reading ${it.second}" }
        if (missing.isNotEmpty()) add("Not allowed: ${missing.joinToString()}.")
    }
    return parts.joinToString(" ")
}

private fun and(words: List<String>): String =
    if (words.size == 1) words.single() else words.dropLast(1).joinToString() + " and " + words.last()
