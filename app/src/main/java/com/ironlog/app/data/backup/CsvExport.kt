package com.ironlog.app.data.backup

import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.formatDecimal
import com.ironlog.app.domain.kgToUnit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val csvDate = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/**
 * Finished workouts as CSV for spreadsheets: one row per completed set, oldest first, weight in
 * [unit]. Not a backup: it cannot be imported.
 */
fun workoutsCsv(workouts: List<WorkoutWithExercises>, unit: WeightUnit, zone: ZoneId = ZoneId.systemDefault()): String {
    val out = StringBuilder()
    out.append("date,workout,exercise,set,type,weight,unit,reps,duration_seconds,notes\n")
    workouts
        .filter { it.workout.endedAt != null }
        .sortedBy { it.workout.startedAt }
        .forEach { w ->
            val date = Instant.ofEpochMilli(w.workout.startedAt).atZone(zone).format(csvDate)
            w.orderedExercises.forEach { e ->
                e.orderedSets.filter { it.done }.forEachIndexed { i, set ->
                    val row = listOf(
                        date,
                        w.workout.name,
                        e.exercise.name,
                        (i + 1).toString(),
                        set.type.label,
                        set.weightKg?.let { formatDecimal(kgToUnit(it, unit), 2) }.orEmpty(),
                        if (set.weightKg != null) unit.label else "",
                        set.reps?.toString().orEmpty(),
                        set.durationSec?.toString().orEmpty(),
                        e.workoutExercise.notes,
                    )
                    out.append(row.joinToString(",") { csvField(it) }).append('\n')
                }
            }
        }
    return out.toString()
}

private fun csvField(value: String): String =
    if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value
