package com.ironlog.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.GoalKind
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.muscleFromName
import com.ironlog.app.data.model.SetType
import com.ironlog.app.domain.RecordKind
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "exercise")
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val muscle: MuscleGroup,
    val equipment: Equipment,
    val type: ExerciseType = ExerciseType.WEIGHT_REPS,
    val isCustom: Boolean = false,
    /** Rest after each set; null means the default from settings. */
    val restSeconds: Int? = null,
    val notes: String = "",
    /** Muscles that work along with [muscle]; they count as half a set in the statistics. */
    @ColumnInfo(defaultValue = "")
    val secondaryMuscles: List<MuscleGroup> = emptyList(),
)

@Serializable
@Entity(tableName = "routine")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val notes: String = "",
    val position: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "routine_exercise",
    foreignKeys = [
        ForeignKey(RoutineEntity::class, ["id"], ["routineId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("routineId"), Index("exerciseId")],
)
data class RoutineExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long,
    val exerciseId: Long,
    val position: Int,
    val notes: String = "",
    val restSeconds: Int? = null,
    /** Exercises next to each other with the same id form a superset; null = not in one. */
    val supersetId: Int? = null,
)

@Serializable
@Entity(
    tableName = "routine_set",
    foreignKeys = [
        ForeignKey(RoutineExerciseEntity::class, ["id"], ["routineExerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("routineExerciseId")],
)
data class RoutineSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineExerciseId: Long,
    val position: Int,
    val type: SetType = SetType.NORMAL,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSec: Int? = null,
)

/** A workout with [endedAt] == null is the one in progress. There is at most one. */
@Serializable
@Entity(tableName = "workout", indices = [Index("startedAt")])
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val notes: String = "",
    val startedAt: Long,
    val endedAt: Long? = null,
    val routineId: Long? = null,
)

@Serializable
@Entity(
    tableName = "workout_exercise",
    foreignKeys = [
        ForeignKey(WorkoutEntity::class, ["id"], ["workoutId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("workoutId"), Index("exerciseId")],
)
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseId: Long,
    val position: Int,
    val notes: String = "",
    val restSeconds: Int? = null,
    /** Exercises next to each other with the same id form a superset; null = not in one. */
    val supersetId: Int? = null,
)

@Serializable
@Entity(
    tableName = "workout_set",
    foreignKeys = [
        ForeignKey(WorkoutExerciseEntity::class, ["id"], ["workoutExerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("workoutExerciseId")],
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long,
    val position: Int,
    val type: SetType = SetType.NORMAL,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSec: Int? = null,
    val done: Boolean = false,
)

/** Something the user measures, like "Left arm" in "cm". Name and unit are free text. */
@Serializable
@Entity(tableName = "measurement_type")
data class MeasurementTypeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val unit: String,
    val position: Int = 0,
)

@Serializable
@Entity(
    tableName = "measurement",
    foreignKeys = [
        ForeignKey(MeasurementTypeEntity::class, ["id"], ["typeId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("typeId"), Index("takenAt")],
)
data class MeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val typeId: Long,
    val value: Double,
    val takenAt: Long,
    /** Read from Health Connect (a scale, another app), so it is never sent back there. */
    @ColumnInfo(defaultValue = "0")
    val fromHealth: Boolean = false,
)

/**
 * A target the owner set. [target] and [startValue] are in kg for weight records, reps or seconds
 * for the other records, the measurement's own unit for body goals, and workouts for weekly goals.
 * A goal goes away with the exercise or measurement it is about.
 */
@Serializable
@Entity(
    tableName = "goal",
    foreignKeys = [
        ForeignKey(ExerciseEntity::class, ["id"], ["exerciseId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(MeasurementTypeEntity::class, ["id"], ["measurementTypeId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("exerciseId"), Index("measurementTypeId")],
)
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: GoalKind,
    val exerciseId: Long? = null,
    val recordKind: RecordKind? = null,
    val measurementTypeId: Long? = null,
    val target: Double,
    val startValue: Double = 0.0,
    val deadline: Long? = null,
    val createdAt: Long,
    /** When the target was first reached. Cleared when the target is changed, so it is worked towards again. */
    val achievedAt: Long? = null,
    /** Replaced weekly goals are kept but no longer shown. */
    val archived: Boolean = false,
)

/** A progress photo. The image is a file in the app's private storage, named [fileName]. */
@Serializable
@Entity(tableName = "progress_photo", indices = [Index("takenAt")])
data class ProgressPhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val takenAt: Long,
    /** "Front", "Side", "Back" or empty. */
    val pose: String = "",
    val note: String = "",
)

class Converters {
    @TypeConverter
    fun musclesToText(muscles: List<MuscleGroup>): String = muscles.joinToString(",") { it.name }

    @TypeConverter
    fun textToMuscles(text: String): List<MuscleGroup> =
        text.split(',').mapNotNull { muscleFromName(it) }.distinct()

    @TypeConverter
    fun muscleToText(muscle: MuscleGroup): String = muscle.name

    /** Old names map to their new muscle; a name no version knows reads as Other, never a crash. */
    @TypeConverter
    fun textToMuscle(text: String): MuscleGroup = muscleFromName(text) ?: MuscleGroup.OTHER
}

/**
 * One message of the conversation with the coach, [role] "user" or "model". Answers carry the
 * tokens they cost. Not part of backups: the conversation is disposable.
 */
@Entity(tableName = "coach_message")
data class CoachMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val text: String,
    val createdAt: Long,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    /** Routines the coach built in this answer, as JSON (see CoachRoutines.kt); null for a plain answer. */
    val routines: String? = null,
) {
    companion object {
        const val USER = "user"
        const val MODEL = "model"
    }
}

// ---- Read models (joined rows) ----

/** How often and how recently an exercise was done in finished workouts. */
data class ExerciseUse(val exerciseId: Long, val lastUsed: Long, val sessions: Int)

data class RoutineExerciseWithSets(
    @Embedded val routineExercise: RoutineExerciseEntity,
    @Relation(parentColumn = "exerciseId", entityColumn = "id")
    val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "routineExerciseId")
    val sets: List<RoutineSetEntity>,
)

data class RoutineWithExercises(
    @Embedded val routine: RoutineEntity,
    @Relation(entity = RoutineExerciseEntity::class, parentColumn = "id", entityColumn = "routineId")
    val exercises: List<RoutineExerciseWithSets>,
) {
    val orderedExercises: List<RoutineExerciseWithSets>
        get() = exercises.sortedBy { it.routineExercise.position }
}

data class WorkoutExerciseWithSets(
    @Embedded val workoutExercise: WorkoutExerciseEntity,
    @Relation(parentColumn = "exerciseId", entityColumn = "id")
    val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "workoutExerciseId")
    val sets: List<WorkoutSetEntity>,
) {
    val orderedSets: List<WorkoutSetEntity> get() = sets.sortedBy { it.position }
}

data class WorkoutWithExercises(
    @Embedded val workout: WorkoutEntity,
    @Relation(entity = WorkoutExerciseEntity::class, parentColumn = "id", entityColumn = "workoutId")
    val exercises: List<WorkoutExerciseWithSets>,
) {
    val orderedExercises: List<WorkoutExerciseWithSets>
        get() = exercises.sortedBy { it.workoutExercise.position }
}

/** One completed set of an exercise together with the workout it belongs to. */
data class HistorySet(
    @Embedded val set: WorkoutSetEntity,
    val workoutId: Long,
    val workoutName: String,
    val startedAt: Long,
)

/** One workout_exercise row of an exercise and when its workout started. */
data class ExerciseEntryRef(val workoutExerciseId: Long, val startedAt: Long)
