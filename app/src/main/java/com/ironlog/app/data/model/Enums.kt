package com.ironlog.app.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Coarse body area, used for filter chips and to group muscles in pickers. */
enum class MuscleArea(val label: String) {
    CHEST("Chest"),
    BACK("Back"),
    SHOULDERS("Shoulders"),
    ARMS("Arms"),
    CORE("Core"),
    LEGS("Legs"),
    FULL_BODY("Full body"),
    CARDIO("Cardio"),
    OTHER("Other"),
}

/**
 * Muscle an exercise trains, as main or secondary muscle. Used for filters, statistics and the body
 * figure. Stored by name in the database and in backups; older names map through [muscleFromName].
 */
@Serializable(with = MuscleGroupSerializer::class)
enum class MuscleGroup(val label: String, val area: MuscleArea) {
    CHEST("Chest", MuscleArea.CHEST),
    FRONT_DELTS("Front delts", MuscleArea.SHOULDERS),
    SIDE_DELTS("Side delts", MuscleArea.SHOULDERS),
    REAR_DELTS("Rear delts", MuscleArea.SHOULDERS),
    BICEPS("Biceps", MuscleArea.ARMS),
    TRICEPS("Triceps", MuscleArea.ARMS),
    FOREARMS("Forearms", MuscleArea.ARMS),
    TRAPS("Traps", MuscleArea.BACK),
    LATS("Lats", MuscleArea.BACK),
    UPPER_BACK("Upper back", MuscleArea.BACK),
    LOWER_BACK("Lower back", MuscleArea.BACK),
    ABS("Abs", MuscleArea.CORE),
    OBLIQUES("Obliques", MuscleArea.CORE),
    GLUTES("Glutes", MuscleArea.LEGS),
    QUADS("Quads", MuscleArea.LEGS),
    HAMSTRINGS("Hamstrings", MuscleArea.LEGS),
    ADDUCTORS("Adductors", MuscleArea.LEGS),
    CALVES("Calves", MuscleArea.LEGS),
    FULL_BODY("Full body", MuscleArea.FULL_BODY),
    CARDIO("Cardio", MuscleArea.CARDIO),
    OTHER("Other", MuscleArea.OTHER),
}

/** Names used before version 0.3.0, when back, shoulders and core were one muscle each. */
private val LegacyMuscles = mapOf(
    "BACK" to MuscleGroup.LATS,
    "SHOULDERS" to MuscleGroup.FRONT_DELTS,
    "CORE" to MuscleGroup.ABS,
)

/** The muscle stored under [name], including the names of older versions; null if unknown. */
fun muscleFromName(name: String): MuscleGroup? =
    MuscleGroup.entries.firstOrNull { it.name == name } ?: LegacyMuscles[name]

/** Writes the name; reads old names too, and an unknown name as [MuscleGroup.OTHER]. */
object MuscleGroupSerializer : KSerializer<MuscleGroup> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("MuscleGroup", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: MuscleGroup) = encoder.encodeString(value.name)
    override fun deserialize(decoder: Decoder): MuscleGroup = muscleFromName(decoder.decodeString()) ?: MuscleGroup.OTHER
}

enum class Equipment(val label: String) {
    BARBELL("Barbell"),
    DUMBBELL("Dumbbell"),
    MACHINE("Machine"),
    CABLE("Cable"),
    BODYWEIGHT("Bodyweight"),
    KETTLEBELL("Kettlebell"),
    BAND("Band"),
    SMITH("Smith machine"),
    EZ_BAR("EZ bar"),
    OTHER("Other"),
}

/** Which numbers a set of this exercise records. */
enum class ExerciseType(val label: String) {
    WEIGHT_REPS("Weight & reps"),
    REPS_ONLY("Reps only"),
    DURATION("Duration"),
}

enum class SetType(val short: String, val label: String) {
    NORMAL("", "Normal"),
    WARMUP("W", "Warm-up"),
    DROP("D", "Drop set"),
    FAILURE("F", "Failure"),
    ;

    fun next(): SetType = entries[(ordinal + 1) % entries.size]
}

enum class WeightUnit(val label: String) { KG("kg"), LB("lb") }

/** What a goal counts: workouts each week, a lift record, or a body measurement. */
enum class GoalKind { WEEKLY_WORKOUTS, LIFT, MEASUREMENT }

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Accent colors the user can pick in settings. */
enum class Accent(val label: String, val argb: Long) {
    ORANGE("Orange", 0xFFFF6B2C),
    BLUE("Blue", 0xFF3D8BFF),
    GREEN("Green", 0xFF22C17E),
    PURPLE("Purple", 0xFF9B6BFF),
    RED("Red", 0xFFFF4D5E),
    TEAL("Teal", 0xFF17BEBB),
    PINK("Pink", 0xFFFF5FA2),
    YELLOW("Yellow", 0xFFFFC233),
}
