package com.ironlog.app.domain

import com.ironlog.app.data.coach.CoachError
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.WeightUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.math.roundToInt

/** One exercise of a routine the coach built. For a timed exercise [reps] is seconds. */
@Serializable
data class PlannedExercise(
    val exercise: String,
    val superset: String? = null,
    val sets: Int,
    val reps: Int,
    val weightKg: Double? = null,
    val restSeconds: Int? = null,
)

/** A routine the coach built; [savedAs] is the routine it was saved as. */
@Serializable
data class PlannedRoutine(
    val name: String,
    val notes: String = "",
    val exercises: List<PlannedExercise>,
    val savedAs: Long? = null,
)

data class CoachRoutines(val message: String, val routines: List<PlannedRoutine>)

private const val MaxRoutines = 7
private const val MaxExercises = 12
private val SetRange = 1..10
private val RepRange = 1..50
private val SecondRange = 5..600
private val RestRange = 0..600

private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
private val listSerializer = ListSerializer(PlannedRoutine.serializer())

@Serializable private data class RawExercise(
    val exercise: String = "",
    val superset: String? = null,
    val sets: Int = 0,
    val reps: Int = 0,
    val weightKg: Double? = null,
    val restSeconds: Int? = null,
)

@Serializable private data class RawRoutine(val name: String = "", val notes: String? = null, val exercises: List<RawExercise> = emptyList())

@Serializable private data class RawAnswer(val message: String = "", val routines: List<RawRoutine> = emptyList())

private fun type(name: String) = buildJsonObject { put("type", JsonPrimitive(name)) }

private fun nullable(name: String) = buildJsonObject { put("type", JsonArray(listOf(JsonPrimitive(name), JsonPrimitive("null")))) }

private fun obj(required: List<String>, vararg properties: Pair<String, JsonObject>) = buildJsonObject {
    put("type", JsonPrimitive("object"))
    put("properties", JsonObject(properties.toMap()))
    put("required", JsonArray(required.map(::JsonPrimitive)))
}

private fun array(items: JsonObject) = buildJsonObject {
    put("type", JsonPrimitive("array"))
    put("items", items)
}

/**
 * The JSON schema of a routine answer. The exercise is one of [exerciseNames], so the model can only
 * pick exercises that exist. Limits are checked by [parseRoutines], which keeps the schema small.
 */
fun routineSchema(exerciseNames: List<String>): JsonObject {
    val exercise = buildJsonObject {
        put("type", JsonPrimitive("string"))
        put("enum", JsonArray(exerciseNames.distinct().sorted().map(::JsonPrimitive)))
    }
    val plannedExercise = obj(
        listOf("exercise", "sets", "reps"),
        "exercise" to exercise,
        "superset" to nullable("string"),
        "sets" to type("integer"),
        "reps" to type("integer"),
        "weightKg" to nullable("number"),
        "restSeconds" to nullable("integer"),
    )
    val routine = obj(listOf("name", "exercises"), "name" to type("string"), "notes" to type("string"), "exercises" to array(plannedExercise))
    return obj(listOf("message", "routines"), "message" to type("string"), "routines" to array(routine))
}

/**
 * Reads a routine answer: exercises are matched to [library] by name in any letter case (and take
 * its spelling), unknown ones and empty routines are dropped, and the limits are applied.
 */
fun parseRoutines(text: String, library: List<ExerciseEntity>): CoachRoutines {
    val raw = try {
        json.decodeFromString<RawAnswer>(text)
    } catch (e: SerializationException) {
        throw CoachError.Server(0, "Unreadable answer")
    } catch (e: IllegalArgumentException) {
        throw CoachError.Server(0, "Unreadable answer")
    }
    val byName = library.associateBy { it.name.trim().lowercase() }
    val routines = raw.routines.mapIndexedNotNull { index, r ->
        val exercises = r.exercises.mapNotNull { e -> byName[e.exercise.trim().lowercase()]?.let { planned(e, it) } }.take(MaxExercises)
        if (exercises.isEmpty()) null
        else PlannedRoutine(name = r.name.trim().ifEmpty { "Routine ${index + 1}" }, notes = r.notes.orEmpty().trim(), exercises = exercises)
    }.take(MaxRoutines)
    val message = raw.message.trim()
    if (routines.isEmpty() && message.isEmpty()) throw CoachError.EmptyAnswer
    return CoachRoutines(message.ifEmpty { if (routines.size == 1) "Here is a routine." else "Here are ${routines.size} routines." }, routines)
}

private fun planned(e: RawExercise, match: ExerciseEntity): PlannedExercise {
    val timed = match.type == ExerciseType.DURATION
    val weight = e.weightKg?.takeIf { match.type == ExerciseType.WEIGHT_REPS && it > 0 }?.let { (it * 100).roundToInt() / 100.0 }
    return PlannedExercise(
        exercise = match.name,
        superset = e.superset?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
        sets = e.sets.coerceIn(SetRange),
        reps = e.reps.coerceIn(if (timed) SecondRange else RepRange),
        weightKg = weight,
        restSeconds = e.restSeconds?.coerceIn(RestRange),
    )
}

fun encodeRoutines(routines: List<PlannedRoutine>): String = json.encodeToString(listSerializer, routines)

/** The routines stored with a coach answer; none when there are none or they cannot be read. */
fun decodeRoutines(text: String?): List<PlannedRoutine> =
    text?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() }.orEmpty()

/** "Bench Press (Barbell)  4 × 8  80 kg", "Plank  3 × 45 s", "Chest Dip  3 × 12". */
fun routineLine(e: PlannedExercise, type: ExerciseType, unit: WeightUnit): String {
    val amount = if (type == ExerciseType.DURATION) "${e.sets} × ${e.reps} s" else "${e.sets} × ${e.reps}"
    val weight = e.weightKg?.takeIf { type == ExerciseType.WEIGHT_REPS }?.let { "  " + formatWeight(it, unit) }.orEmpty()
    return "${e.exercise}  $amount$weight"
}

/** The routines as plain text, for the conversation sent with later questions. */
fun routinesText(routines: List<PlannedRoutine>, library: List<ExerciseEntity>, unit: WeightUnit): String {
    val types = library.associate { it.name.lowercase() to it.type }
    return routines.joinToString("\n\n", prefix = "Routines in this answer:\n") { r ->
        val head = if (r.notes.isBlank()) r.name else "${r.name}: ${r.notes}"
        val lines = r.exercises.joinToString("\n") { e ->
            "- " + routineLine(e, types[e.exercise.lowercase()] ?: ExerciseType.WEIGHT_REPS, unit) +
                e.superset?.let { ", superset $it" }.orEmpty() + e.restSeconds?.let { ", rest $it s" }.orEmpty()
        }
        "$head\n$lines"
    }
}

/** Added to the coach's instructions for a routine request. */
const val ROUTINE_INSTRUCTIONS = """The person asks you to build workout routines. Answer in JSON that follows the schema.
- message: 2 to 4 short plain-text sentences on how the routines fit their training and their request.
- routines: 1 to 7 routines, one per training day of the split, each with 3 to 10 exercises chosen only from the exercise names in the schema. Keep the name short, like "Upper A"; notes can be empty.
- superset: the same letter (A, B, ...) for exercises done back to back, placed next to each other; otherwise null.
- sets: working sets, 1 to 10. reps: reps per set; for timed exercises such as Plank, seconds.
- weightKg: a starting weight in kg from their recent sets and records in the summary, or null when there is no history or no weight is used.
- restSeconds: rest after each set, or null for the default."""
