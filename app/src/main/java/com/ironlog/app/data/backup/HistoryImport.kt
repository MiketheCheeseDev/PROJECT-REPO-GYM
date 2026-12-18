package com.ironlog.app.data.backup

import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.domain.unitToKg
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** The app a workout history file came from. */
enum class ImportSource(val label: String) { HEVY("Hevy"), STRONG("Strong") }

class ImportException(message: String) : Exception(message)

data class ImportedSet(val type: SetType, val weightKg: Double?, val reps: Int?, val durationSec: Int?)

/** One exercise of a workout; exercises with the same [superset] number next to each other form a superset. */
data class ImportedExercise(val name: String, val notes: String, val superset: Int?, val sets: List<ImportedSet>)

data class ImportedWorkout(
    val name: String,
    val startedAt: Long,
    val endedAt: Long,
    val notes: String,
    val exercises: List<ImportedExercise>,
)

/** [assumedUnit] is set when the file did not say its weight unit and the chosen one was used. */
data class ImportedHistory(val source: ImportSource, val workouts: List<ImportedWorkout>, val assumedUnit: WeightUnit? = null)

/**
 * Reads a CSV export from Hevy or Strong. Columns are found by name, so their order does not matter.
 * Hevy says its unit in the header; Strong's older files do not, so their weights are read in [strongUnit].
 */
fun parseHistory(text: String, strongUnit: WeightUnit, zone: ZoneId = ZoneId.systemDefault()): ImportedHistory {
    val rows = parseCsv(text).filter { row -> row.any { it.isNotBlank() } }
    if (rows.isEmpty()) throw ImportException("The file is empty")
    val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
    val body = rows.drop(1)
    return when {
        "exercise_title" in header && "start_time" in header -> ImportedHistory(ImportSource.HEVY, hevy(header, body, zone))
        "exercise name" in header && "set order" in header -> {
            val weight = header.firstOrNull { it.startsWith("weight") }
            val named = weight != null && ("(kg" in weight || "(lb" in weight)
            ImportedHistory(ImportSource.STRONG, strong(header, body, strongUnit, zone), assumedUnit = strongUnit.takeUnless { named })
        }
        else -> throw ImportException("This is not a workout export from Hevy or Strong")
    }
}

private class Columns(private val header: List<String>) {
    fun find(predicate: (String) -> Boolean): Int? = header.indexOfFirst(predicate).takeIf { it >= 0 }
    fun named(name: String): Int? = find { it == name }
    fun named(name: String, prefix: String): Int? = named(name) ?: find { it.startsWith(prefix) }
    fun header(index: Int): String = header[index]
}

private fun List<String>.at(index: Int?): String = index?.let { getOrNull(it) }?.trim().orEmpty()

private fun hevy(header: List<String>, rows: List<List<String>>, zone: ZoneId): List<ImportedWorkout> {
    val col = Columns(header)
    val title = col.named("title")
    val start = col.named("start_time")
    val end = col.named("end_time")
    val description = col.named("description")
    val exercise = col.named("exercise_title")
    val superset = col.named("superset_id")
    val exerciseNotes = col.named("exercise_notes")
    val index = col.named("set_index")
    val type = col.named("set_type")
    val kg = col.named("weight_kg")
    val lb = col.named("weight_lbs")
    val reps = col.named("reps")
    val seconds = col.named("duration_seconds")
    return rows.groupBy { it.at(start) to it.at(title) }.map { (_, sets) ->
        val first = sets.first()
        val started = parseDate(first.at(start), zone)
        ImportedWorkout(
            name = first.at(title).ifBlank { "Workout" },
            startedAt = started,
            endedAt = first.at(end).takeIf { it.isNotBlank() }?.let { parseDate(it, zone) }?.coerceAtLeast(started) ?: started,
            notes = first.at(description),
            exercises = blocks(sets, name = { it.at(exercise) }, order = { it.at(index).toIntOrNull() }) { block ->
                ImportedExercise(
                    name = block.first().at(exercise),
                    notes = block.first().at(exerciseNotes),
                    superset = block.first().at(superset).toIntOrNull(),
                    sets = block.mapNotNull { row ->
                        set(
                            type = when (row.at(type).lowercase(Locale.ROOT)) {
                                "warmup" -> SetType.WARMUP
                                "dropset" -> SetType.DROP
                                "failure" -> SetType.FAILURE
                                else -> SetType.NORMAL
                            },
                            weightKg = number(row.at(kg)) ?: number(row.at(lb))?.let { unitToKg(it, WeightUnit.LB) },
                            reps = number(row.at(reps)),
                            seconds = number(row.at(seconds)),
                        )
                    },
                )
            },
        )
    }
}

private fun strong(header: List<String>, rows: List<List<String>>, unit: WeightUnit, zone: ZoneId): List<ImportedWorkout> {
    val col = Columns(header)
    val number = col.named("workout #")
    val date = col.named("date")
    val title = col.named("workout name")
    val duration = col.named("duration", "duration")
    val exercise = col.named("exercise name")
    val order = col.named("set order")
    val weight = col.named("weight", "weight")
    val reps = col.named("reps")
    val seconds = col.named("seconds")
    val notes = col.named("notes")
    val workoutNotes = col.named("workout notes")
    val weightUnit = weight?.let { col.header(it) }?.let { h ->
        when {
            "(lb" in h -> WeightUnit.LB
            "(kg" in h -> WeightUnit.KG
            else -> unit
        }
    } ?: unit
    val durationInSeconds = duration?.let { "(sec" in col.header(it) } ?: false
    return rows.groupBy { Triple(it.at(number), it.at(date), it.at(title)) }.map { (_, sets) ->
        val first = sets.first()
        val started = parseDate(first.at(date), zone)
        val length = if (durationInSeconds) number(first.at(duration))?.toLong() else parseDuration(first.at(duration))
        ImportedWorkout(
            name = first.at(title).ifBlank { "Workout" },
            startedAt = started,
            endedAt = started + (length ?: 0L) * 1000,
            notes = first.at(workoutNotes),
            exercises = blocks(sets, name = { it.at(exercise) }, order = { null }) { block ->
                ImportedExercise(
                    name = block.first().at(exercise),
                    notes = block.map { it.at(notes) }.firstOrNull { it.isNotBlank() }.orEmpty(),
                    superset = null,
                    sets = block.mapNotNull { row ->
                        val setType = when (val o = row.at(order).uppercase(Locale.ROOT)) {
                            "W" -> SetType.WARMUP
                            "D" -> SetType.DROP
                            "F" -> SetType.FAILURE
                            else -> if (o.toIntOrNull() != null) SetType.NORMAL else return@mapNotNull null
                        }
                        set(setType, number(row.at(weight))?.let { unitToKg(it, weightUnit) }, number(row.at(reps)), number(row.at(seconds)))
                    },
                )
            },
        )
    }.map { w -> w.copy(exercises = w.exercises.filter { it.sets.isNotEmpty() }) }
}

/** Rows next to each other with the same exercise are one exercise; a set number that starts again starts a new one. */
private fun blocks(
    rows: List<List<String>>,
    name: (List<String>) -> String,
    order: (List<String>) -> Int?,
    make: (List<List<String>>) -> ImportedExercise,
): List<ImportedExercise> {
    val out = mutableListOf<List<List<String>>>()
    var current = mutableListOf<List<String>>()
    for (row in rows) {
        val previous = current.lastOrNull()
        val restarts = previous != null && order(row)?.let { now -> order(previous)?.let { now <= it } } == true
        if (previous != null && (name(previous) != name(row) || restarts)) {
            out += current
            current = mutableListOf()
        }
        current += row
    }
    if (current.isNotEmpty()) out += current
    return out.filter { name(it.first()).isNotBlank() }.map(make)
}

/** A set with at least one number; zeros mean "not filled in". */
private fun set(type: SetType, weightKg: Double?, reps: Double?, seconds: Double?): ImportedSet? {
    val s = ImportedSet(
        type = type,
        weightKg = weightKg?.takeIf { it > 0 },
        reps = reps?.toInt()?.takeIf { it > 0 },
        durationSec = seconds?.toInt()?.takeIf { it > 0 },
    )
    return s.takeIf { it.weightKg != null || it.reps != null || it.durationSec != null }
}

/** "80", "80.5" or "80,5". */
private fun number(text: String): Double? = text.takeIf { it.isNotBlank() }?.replace(',', '.')?.toDoubleOrNull()

private val DatePatterns = listOf(
    "d MMM yyyy, HH:mm", "d MMM yyyy, H:mm", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm",
).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

private fun parseDate(text: String, zone: ZoneId): Long {
    val clean = text.trim().replace("Sept ", "Sep ")
    for (format in DatePatterns) {
        try {
            return LocalDateTime.parse(clean, format).atZone(zone).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
        }
    }
    throw ImportException("Could not read the date \"$text\"")
}

/** "1h 5m", "52m", "45s" or plain seconds. */
private fun parseDuration(text: String): Long? {
    val t = text.trim().lowercase(Locale.ROOT)
    if (t.isEmpty()) return null
    t.toLongOrNull()?.let { return it }
    val parts = Regex("(\\d+)\\s*([hms])").findAll(t).toList()
    if (parts.isEmpty()) return null
    return parts.sumOf { m ->
        val n = m.groupValues[1].toLong()
        when (m.groupValues[2]) {
            "h" -> n * 3600
            "m" -> n * 60
            else -> n
        }
    }
}

/**
 * Splits CSV text into rows and fields: quoted fields may hold commas, quotes ("") and line breaks.
 * The separator is a comma, or a semicolon when the first line has more of those.
 */
fun parseCsv(text: String): List<List<String>> {
    val src = text.removePrefix("\uFEFF")
    val firstLine = src.substringBefore('\n')
    val separator = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var i = 0
    while (i < src.length) {
        val ch = src[i]
        when {
            quoted && ch == '"' && src.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
            ch == '"' && (quoted || field.isEmpty()) -> quoted = !quoted
            quoted -> field.append(ch)
            ch == separator -> { row += field.toString(); field.clear() }
            ch == '\r' -> Unit
            ch == '\n' -> { row += field.toString(); field.clear(); rows += row; row = mutableListOf() }
            else -> field.append(ch)
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) { row += field.toString(); rows += row }
    return rows
}
