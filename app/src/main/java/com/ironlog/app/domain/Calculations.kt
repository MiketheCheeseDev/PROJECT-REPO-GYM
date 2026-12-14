package com.ironlog.app.domain

import com.ironlog.app.data.db.WorkoutExerciseWithSets
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

const val KG_PER_LB = 0.45359237

/** Estimated one-rep max (Epley). Null when the set has no weight or reps. */
fun estimatedOneRepMax(weightKg: Double?, reps: Int?): Double? {
    if (weightKg == null || reps == null || reps <= 0 || weightKg <= 0.0) return null
    return if (reps == 1) weightKg else weightKg * (1 + reps / 30.0)
}

/** Weight × reps of a completed working set. Warm-ups and incomplete sets count as zero. */
fun setVolumeKg(set: WorkoutSetEntity): Double {
    if (!set.done || set.type == SetType.WARMUP) return 0.0
    val w = set.weightKg ?: return 0.0
    val r = set.reps ?: return 0.0
    return w * r
}

fun exerciseVolumeKg(exercise: WorkoutExerciseWithSets): Double = exercise.sets.sumOf(::setVolumeKg)

fun workoutVolumeKg(workout: WorkoutWithExercises): Double = workout.exercises.sumOf(::exerciseVolumeKg)

fun completedSetCount(workout: WorkoutWithExercises): Int = workout.exercises.sumOf { ex -> ex.sets.count { it.done } }

// ---- Units ----

fun kgToUnit(kg: Double, unit: WeightUnit): Double = if (unit == WeightUnit.KG) kg else kg / KG_PER_LB

fun unitToKg(value: Double, unit: WeightUnit): Double = if (unit == WeightUnit.KG) value else value * KG_PER_LB

/** Trims trailing zeros: 80.0 -> "80", 82.5 -> "82.5", 61.234 -> "61.23". Always uses "." as decimal mark. */
fun formatDecimal(value: Double, maxDecimals: Int = 2): String {
    val factor = Math.pow(10.0, maxDecimals.toDouble())
    val rounded = (value * factor).roundToLong() / factor
    val pattern = if (maxDecimals > 0) "0." + "#".repeat(maxDecimals) else "0"
    return DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).format(rounded)
}

/** Weight value only (no unit) in the display unit, as typed into a field. */
fun formatWeightValue(kg: Double?, unit: WeightUnit): String =
    if (kg == null) "" else formatDecimal(kgToUnit(kg, unit))

fun formatWeight(kg: Double, unit: WeightUnit): String = "${formatDecimal(kgToUnit(kg, unit))} ${unit.label}"

/** Large numbers with thousands separators, no decimals: 12345.6 -> "12'346" style per locale. */
fun formatVolume(kg: Double, unit: WeightUnit): String {
    val v = kgToUnit(kg, unit)
    val text = DecimalFormat("#,##0").format(v)
    return "$text ${unit.label}"
}

/** Parses user input. Accepts "," or "." as decimal mark. Blank or invalid gives null. */
fun parseDecimal(text: String): Double? {
    val t = text.trim().replace(',', '.')
    if (t.isEmpty()) return null
    return t.toDoubleOrNull()?.takeIf { it >= 0 && it.isFinite() }
}

fun parseInt(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it >= 0 }

fun nearlyEqual(a: Double?, b: Double?, epsilon: Double = 0.001): Boolean {
    if (a == null || b == null) return a == b
    return abs(a - b) < epsilon
}

// ---- Time ----

/** "1:05:09" or "5:09" for a running clock. */
fun formatClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** "1h 5min" or "45min" for a finished duration. */
fun formatDuration(millis: Long): String {
    val totalMin = (millis / 60_000).coerceAtLeast(0)
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}min"
        h > 0 -> "${h}h"
        else -> "${m}min"
    }
}

/** Rest times and durations: 90 -> "1:30", 45 -> "0:45". */
fun formatSeconds(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

/** Parses "1:30", "90" or "1:30:00" into seconds. */
fun parseSeconds(text: String): Int? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val parts = t.split(':')
    if (parts.any { it.toIntOrNull() == null }) return null
    val nums = parts.map { it.toInt() }
    return when (nums.size) {
        1 -> nums[0]
        2 -> nums[0] * 60 + nums[1]
        3 -> nums[0] * 3600 + nums[1] * 60 + nums[2]
        else -> null
    }?.takeIf { it >= 0 }
}
