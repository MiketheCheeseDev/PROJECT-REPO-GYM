package com.ironlog.app.data.backup

import androidx.room.withTransaction
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.domain.normalizeSupersets
import kotlinx.coroutines.flow.first
import com.ironlog.app.data.model.WeightUnit
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** What an import would write, shown before anything is written. */
data class ImportPreview(
    val source: ImportSource,
    val workouts: Int,
    val sets: Int,
    /** Exercises with no match in the app, which the import adds under Other. */
    val newExercises: List<String>,
    /** Workouts that are already in the app and are skipped. */
    val alreadyHere: Int,
    val from: Long?,
    val to: Long?,
)

/** Writes a history read by [parseHistory] into the app, in one transaction. */
class HistoryImporter(private val db: IronlogDatabase) {
    private val workoutDao = db.workoutDao()
    private val exerciseDao = db.exerciseDao()

    suspend fun preview(history: ImportedHistory): ImportPreview {
        val (fresh, skipped) = split(history)
        val known = exerciseDao.getAll().map { key(it.name) }.toSet()
        return ImportPreview(
            source = history.source,
            workouts = fresh.size,
            sets = fresh.sumOf { w -> w.exercises.sumOf { it.sets.size } },
            newExercises = fresh.flatMap { w -> w.exercises.map { it.name.trim() } }.distinctBy(::key).filter { key(it) !in known },
            alreadyHere = skipped,
            from = fresh.minOfOrNull { it.startedAt },
            to = fresh.maxOfOrNull { it.startedAt },
        )
    }

    /** Returns how many workouts were written; ones already in the app are skipped. */
    suspend fun import(history: ImportedHistory): Int = db.withTransaction {
        val (fresh, _) = split(history)
        val byName = exerciseDao.getAll().associateBy { key(it.name) }.toMutableMap()
        fresh.sortedBy { it.startedAt }.forEach { w ->
            val workoutId = workoutDao.insertWorkout(WorkoutEntity(name = w.name, notes = w.notes, startedAt = w.startedAt, endedAt = w.endedAt))
            val supersets = normalizeSupersets(w.exercises.map { it.superset })
            w.exercises.forEachIndexed { position, e ->
                val exercise = byName.getOrPut(key(e.name)) { create(e) }
                val weId = workoutDao.insertExercise(
                    WorkoutExerciseEntity(workoutId = workoutId, exerciseId = exercise.id, position = position, notes = e.notes, supersetId = supersets[position]),
                )
                workoutDao.insertSets(
                    e.sets.mapIndexed { i, s ->
                        WorkoutSetEntity(
                            workoutExerciseId = weId, position = i, type = s.type,
                            weightKg = s.weightKg, reps = s.reps, durationSec = s.durationSec, done = true,
                        )
                    },
                )
            }
        }
        fresh.size
    }

    /** Workouts to write, and how many are skipped because one started within a minute of them already. */
    private suspend fun split(history: ImportedHistory): Pair<List<ImportedWorkout>, Int> {
        val starts = workoutDao.observeFinishedStarts().first()
        val fresh = history.workouts.filter { w -> w.exercises.isNotEmpty() && starts.none { abs(it - w.startedAt) < 60_000 } }
        return fresh to history.workouts.count { w -> w.exercises.isNotEmpty() } - fresh.size
    }

    private suspend fun create(e: ImportedExercise): ExerciseEntity {
        val type = when {
            e.sets.any { it.weightKg != null } -> ExerciseType.WEIGHT_REPS
            e.sets.any { it.reps != null } -> ExerciseType.REPS_ONLY
            e.sets.any { it.durationSec != null } -> ExerciseType.DURATION
            else -> ExerciseType.WEIGHT_REPS
        }
        val entity = ExerciseEntity(name = e.name.trim(), muscle = MuscleGroup.OTHER, equipment = equipmentOf(e.name), type = type, isCustom = true)
        return entity.copy(id = exerciseDao.insert(entity))
    }
}

private fun key(name: String) = name.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

/** "Lateral Raise (Dumbbell)" is a dumbbell exercise; a name without equipment in brackets is Other. */
private fun equipmentOf(name: String): Equipment {
    val inBrackets = Regex("\\(([^)]*)\\)\\s*$").find(name.trim())?.groupValues?.get(1)?.trim()?.lowercase(Locale.ROOT) ?: return Equipment.OTHER
    return Equipment.entries.firstOrNull { it.label.lowercase(Locale.ROOT) == inBrackets || it.name.lowercase(Locale.ROOT) == inBrackets.replace(' ', '_') }
        ?: when (inBrackets) {
            "smith machine", "smith" -> Equipment.SMITH
            "ez bar", "ez-bar" -> Equipment.EZ_BAR
            "resistance band", "band" -> Equipment.BAND
            "weighted bodyweight", "assisted bodyweight", "bodyweight" -> Equipment.BODYWEIGHT
            else -> Equipment.OTHER
        }
}

/** "124 workouts with 2,481 sets, 3 Jan 2024 to 12 Dec 2026." and what else the person should know first. */
fun previewText(p: ImportPreview, assumedUnit: WeightUnit?, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
    val count = NumberFormat.getIntegerInstance(locale)
    val date = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).format(date)
    fun plural(n: Int, word: String) = "${count.format(n)} $word${if (n == 1) "" else "s"}"
    val span = when {
        p.from == null || p.to == null -> ""
        day(p.from) == day(p.to) -> ", ${day(p.from)}"
        else -> ", ${day(p.from)} to ${day(p.to)}"
    }
    return buildList {
        add("${plural(p.workouts, "workout")} with ${plural(p.sets, "set")}$span.")
        if (p.newExercises.isNotEmpty()) {
            val shown = p.newExercises.take(3)
            val names = if (p.newExercises.size > 3) shown.joinToString() + " and ${p.newExercises.size - 3} more"
            else shown.dropLast(1).joinToString().let { if (it.isEmpty()) shown.last() else "$it and ${shown.last()}" }
            val head = if (p.newExercises.size == 1) "1 exercise is new and is added" else "${p.newExercises.size} exercises are new and are added"
            add("$head with the muscle Other: $names.")
        }
        if (p.alreadyHere > 0) add("${plural(p.alreadyHere, "workout")} ${if (p.alreadyHere == 1) "is" else "are"} already here and ${if (p.alreadyHere == 1) "is" else "are"} skipped.")
        assumedUnit?.let { add("Weights are read in ${it.label}.") }
    }.joinToString(" ")
}
