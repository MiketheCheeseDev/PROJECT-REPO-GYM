package com.ironlog.app.domain

import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.db.RoutineWithExercises
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.WeightUnit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Everything the coach's summary is built from. [workouts] may include unfinished ones; they are ignored. */
data class CoachData(
    val workouts: List<WorkoutWithExercises>,
    val measurementTypes: List<MeasurementTypeEntity>,
    val measurements: List<MeasurementEntity>,
    val goals: List<GoalProgress>,
    val ranks: List<LiftRank>,
    val routines: List<RoutineWithExercises>,
)

/** Fixed instructions to the model; the training summary follows them in the same system text. */
val COACH_INSTRUCTIONS: String = """
    You are a strength coach inside Ironlog, the user's workout log app. After these instructions comes a summary of their training, built from the app's data just now.

    - Answer from the summary. Quote its numbers with their dates, and say what you compare them with (for example best estimated 1RM now against 12 weeks ago).
    - If the data is too thin to answer, say so plainly and say what to log.
    - For progressive overload, suggest concrete weights and reps from their recent sets.
    - Keep answers short: a few sentences or a short list. Plain text only. Use "- " for lists. No headings, bold, italics or tables.
    - Use the weight unit given in the summary.
    - You cannot change their routines or data. Tell them what to change in the app.
    - Do not diagnose injuries or illness. For pain or an injury, suggest seeing a doctor or physiotherapist.
    - Answer in the language the user writes in.
""".trimIndent()

fun coachSystemText(summary: String): String = COACH_INSTRUCTIONS + "\n\n" + summary

private const val Weeks = 12
private const val MuscleWeeks = 4
private const val TopExercises = 15
private const val RecentSessions = 3
private const val Shortened = "(Summary shortened.)"

/**
 * Plain-text summary of the user's training for the coach, at most [maxChars] long. Sections run
 * from the most useful to the least: header, weeks, main exercises, records, muscle groups,
 * measurements, goals, ranks, routines, notes. When the text would be longer, later sections are
 * cut and the text ends with "(Summary shortened.)".
 */
fun coachSummary(data: CoachData, unit: WeightUnit, today: LocalDate, zone: ZoneId, maxChars: Int = 12_000): String {
    val finished = data.workouts.filter { it.workout.endedAt != null }.sortedByDescending { it.workout.startedAt }
    val from = today.minusWeeks(Weeks.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
    val recent = finished.filter { it.workout.startedAt >= from }
    val f = Formats(unit, zone)

    val sections = listOf(
        header(finished, data, unit, today, zone, f),
        weeks(finished, today, zone, f),
        exercises(finished, recent, from, f),
        records(finished, from, f),
        muscles(recent, today, zone),
        measurements(data, from, f),
        goals(data.goals, unit),
        ranks(data.ranks, f),
        routines(data.routines),
        notes(recent, f),
    ).filter { it.isNotEmpty() }

    return fit(sections, maxChars)
}

/** Joins sections with blank lines, cutting at a line once [maxChars] would be passed. */
private fun fit(sections: List<List<String>>, maxChars: Int): String {
    val full = sections.joinToString("\n\n") { it.joinToString("\n") }
    if (full.length <= maxChars) return full
    val budget = maxChars - Shortened.length - 2
    val out = StringBuilder()
    loop@ for ((i, section) in sections.withIndex()) {
        for ((j, line) in section.withIndex()) {
            val sep = when {
                out.isEmpty() -> ""
                j == 0 && i > 0 -> "\n\n"
                else -> "\n"
            }
            if (out.length + sep.length + line.length > budget) break@loop
            out.append(sep).append(line)
        }
    }
    if (out.isEmpty()) return Shortened.take(maxChars)
    return out.append("\n\n").append(Shortened).toString()
}

private class Formats(val unit: WeightUnit, val zone: ZoneId) {
    private val decimals = if (unit == WeightUnit.KG) 2 else 1

    fun weight(kg: Double): String = "${formatDecimal(kgToUnit(kg, unit), decimals)} ${unit.label}"
    fun oneRm(kg: Double): String = "${formatDecimal(kgToUnit(kg, unit), 1)} ${unit.label}"
    fun volume(kg: Double): String = "${formatDecimal(kgToUnit(kg, unit), 0)} ${unit.label}"
    fun date(millis: Long): String = workoutDate(millis, zone).toString()
}

private fun header(
    finished: List<WorkoutWithExercises>,
    data: CoachData,
    unit: WeightUnit,
    today: LocalDate,
    zone: ZoneId,
    f: Formats,
): List<String> = buildList {
    add("Today: $today (${today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)})")
    add("Weight unit: ${unit.label}")
    if (finished.isEmpty()) {
        add("No workouts logged yet.")
    } else {
        val streak = weekStreak(finished.map { WorkoutPoint(it.workout.startedAt, 0.0) }, today, zone)
        add("Workouts logged: ${finished.size} (first on ${f.date(finished.last().workout.startedAt)}). Weeks in a row with a workout: $streak")
    }
    latestBodyWeightKg(data.measurementTypes, data.measurements)?.let { add("Body weight: ${f.weight(it)}") }
}

private fun weeks(finished: List<WorkoutWithExercises>, today: LocalDate, zone: ZoneId, f: Formats): List<String> {
    if (finished.isEmpty()) return emptyList()
    val points = finished.map { WorkoutPoint(it.workout.startedAt, workoutVolumeKg(it)) }
    return listOf("Workouts and volume per week, last $Weeks weeks (week starting Monday):") +
        weeklyCounts(points, Weeks, today, zone).reversed().map { w ->
            val count = if (w.workouts == 1) "1 workout" else "${w.workouts} workouts"
            if (w.workouts == 0) "- ${w.weekStart}: none" else "- ${w.weekStart}: $count, ${f.volume(w.volumeKg)}"
        }
}

private fun exercises(finished: List<WorkoutWithExercises>, recent: List<WorkoutWithExercises>, from: Long, f: Formats): List<String> {
    val top = topExercises(recent, TopExercises)
    if (top.isEmpty()) return emptyList()
    val lines = mutableListOf("Main exercises, last $Weeks weeks (working sets: done, not warm-up):")
    top.forEach { usage ->
        val e = usage.exercise
        val sessions = finished.mapNotNull { w ->
            val sets = w.exercises.filter { it.exercise.id == e.id }.flatMap { it.orderedSets }.filter { it.isWorkingSet() }
            if (sets.isEmpty()) null else w.workout.startedAt to sets
        }
        val sessionWord = if (usage.sessions == 1) "session" else "sessions"
        var line = "${e.name}: ${usage.sessions} $sessionWord."
        if (e.type == ExerciseType.WEIGHT_REPS) {
            val now = sessions.mapNotNull { (_, sets) -> bestOneRm(sets) }.maxOrNull()
            val before = sessions.filter { it.first < from }.mapNotNull { (_, sets) -> bestOneRm(sets) }.maxOrNull()
            if (now != null) {
                line += " Best estimated 1RM ${f.oneRm(now)}"
                line += if (before != null) ", ${Weeks} weeks ago ${f.oneRm(before)}." else ", no sets before the last $Weeks weeks."
            }
        }
        lines += line
        sessions.take(RecentSessions).forEach { (at, sets) -> lines += "- ${f.date(at)}: ${setsLine(e.type, sets, f)}" }
    }
    return lines
}

private fun bestOneRm(sets: List<WorkoutSetEntity>): Double? = sets.mapNotNull { estimatedOneRepMax(it.weightKg, it.reps) }.maxOrNull()

/** "80 kg × 8, 8, 8; 60 kg × 12", "12, 10 reps" or "1:30, 1:00". */
private fun setsLine(type: ExerciseType, sets: List<WorkoutSetEntity>, f: Formats): String = when (type) {
    ExerciseType.WEIGHT_REPS -> {
        val groups = mutableListOf<Pair<Double?, MutableList<Int>>>()
        sets.filter { it.reps != null }.forEach { s ->
            val last = groups.lastOrNull()
            if (last != null && nearlyEqual(last.first, s.weightKg)) last.second += s.reps!! else groups += s.weightKg to mutableListOf(s.reps!!)
        }
        groups.joinToString("; ") { (kg, reps) -> "${kg?.let(f::weight) ?: "bodyweight"} × ${reps.joinToString(", ")}" }
    }
    ExerciseType.REPS_ONLY -> sets.mapNotNull { it.reps }.joinToString(", ") + " reps"
    ExerciseType.DURATION -> sets.mapNotNull { it.durationSec }.joinToString(", ") { formatSeconds(it) }
}

private fun records(finished: List<WorkoutWithExercises>, from: Long, f: Formats): List<String> {
    val events = recordEvents(finished).filter { it.at >= from }.sortedByDescending { it.at }
    if (events.isEmpty()) return emptyList()
    return listOf("Personal records set in the last $Weeks weeks:") +
        events.map { "- ${f.date(it.at)}, ${it.exercise.name}: ${it.kind.label} ${formatRecordValue(it.kind, it.value, f.unit)}" }
}

private fun muscles(recent: List<WorkoutWithExercises>, today: LocalDate, zone: ZoneId): List<String> {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val lines = (0 until MuscleWeeks).mapNotNull { back ->
        val start = monday.minusWeeks(back.toLong())
        val inWeek = recent.filter { workoutDate(it.workout.startedAt, zone).let { d -> !d.isBefore(start) && d.isBefore(start.plusWeeks(1)) } }
        val sets = muscleSets(inWeek).entries.sortedByDescending { it.value }
        if (sets.isEmpty()) null
        else "- Week of $start: " + sets.joinToString(", ") { "${it.key.label} ${formatDecimal(it.value, 1)}" }
    }
    if (lines.isEmpty()) return emptyList()
    return listOf("Working sets per muscle group, last $MuscleWeeks weeks (secondary muscles count half):") + lines
}

private fun measurements(data: CoachData, from: Long, f: Formats): List<String> {
    val lines = data.measurementTypes.sortedBy { it.position }.mapNotNull { type ->
        val values = data.measurements.filter { it.typeId == type.id }.sortedBy { it.takenAt }
        val latest = values.lastOrNull() ?: return@mapNotNull null
        val unit = type.unit.trim()
        fun v(x: Double) = "${formatDecimal(x, 1)} $unit".trim()
        val before = values.lastOrNull { it.takenAt <= from }
        val change = before?.let {
            val diff = latest.value - it.value
            ", ${if (diff >= 0) "+" else ""}${formatDecimal(diff, 1)} over $Weeks weeks"
        }.orEmpty()
        "- ${type.name}: ${v(latest.value)} on ${f.date(latest.takenAt)}$change"
    }
    if (lines.isEmpty()) return emptyList()
    return listOf("Body measurements (latest):") + lines
}

private fun goals(goals: List<GoalProgress>, unit: WeightUnit): List<String> {
    if (goals.isEmpty()) return emptyList()
    return listOf("Goals:") + goals.map { p ->
        val status = when {
            p.reached -> " (reached)"
            p.missed -> " (deadline missed)"
            p.daysLeft != null -> " (${p.daysLeft} days left)"
            else -> ""
        }
        "- ${goalTitle(p)}: ${goalDetail(p, unit)}$status"
    }
}

private fun ranks(ranks: List<LiftRank>, f: Formats): List<String> {
    val lines = ranks.mapNotNull { r ->
        val level = r.level ?: return@mapNotNull null
        val oneRm = r.oneRepMaxKg ?: return@mapNotNull null
        val next = if (r.nextLevel != null && r.kgToNext != null) ", ${f.weight(r.kgToNext)} more for ${r.nextLevel.label}" else ""
        "- ${r.lift.label}: ${level.label} (estimated 1RM ${f.oneRm(oneRm)}$next)"
    }
    if (lines.isEmpty()) return emptyList()
    return listOf("Strength ranks (estimated 1RM against body weight):") + lines
}

private fun routines(routines: List<RoutineWithExercises>): List<String> {
    if (routines.isEmpty()) return emptyList()
    return listOf("Routines:") + routines.map { r ->
        "- ${r.routine.name}: " + r.orderedExercises.joinToString(", ") { "${it.exercise.name} (${it.sets.size} sets)" }
    }
}

private fun notes(recent: List<WorkoutWithExercises>, f: Formats): List<String> {
    val lines = recent.flatMap { w ->
        val date = f.date(w.workout.startedAt)
        listOfNotNull(w.workout.notes.trim().takeIf { it.isNotEmpty() }?.let { "- $date, ${w.workout.name}: $it" }) +
            w.orderedExercises.mapNotNull { e -> e.workoutExercise.notes.trim().takeIf { it.isNotEmpty() }?.let { "- $date, ${e.exercise.name}: $it" } }
    }
    if (lines.isEmpty()) return emptyList()
    return listOf("Notes from the last $Weeks weeks, newest first:") + lines
}
