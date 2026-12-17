package com.ironlog.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.ironlog.app.data.model.MuscleGroup
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercise ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercise ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<ExerciseEntity>

    @Query("SELECT * FROM exercise WHERE id = :id")
    fun observe(id: Long): Flow<ExerciseEntity?>

    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun get(id: Long): ExerciseEntity?

    @Query("SELECT COUNT(*) FROM exercise")
    suspend fun count(): Int

    @Insert
    suspend fun insert(exercise: ExerciseEntity): Long

    @Insert
    suspend fun insertAll(exercises: List<ExerciseEntity>)

    @Update
    suspend fun update(exercise: ExerciseEntity)

    /** Sets main and secondary muscles (comma separated names) of a built-in exercise. */
    @Query("UPDATE exercise SET muscle = :muscle, secondaryMuscles = :secondary WHERE isCustom = 0 AND name = :name")
    suspend fun updateMuscles(name: String, muscle: MuscleGroup, secondary: String)

    @Delete
    suspend fun delete(exercise: ExerciseEntity)

    /** Per exercise: start of the latest finished workout with it, and in how many it was done. */
    @Query(
        """
        SELECT we.exerciseId AS exerciseId, MAX(w.startedAt) AS lastUsed, COUNT(DISTINCT w.id) AS sessions
        FROM workout_exercise we
        JOIN workout w ON we.workoutId = w.id
        WHERE w.endedAt IS NOT NULL
        GROUP BY we.exerciseId
        """
    )
    fun observeUsage(): Flow<List<ExerciseUse>>

    /** Completed sets of this exercise in finished workouts, oldest first. */
    @Query(
        """
        SELECT ws.*, w.id AS workoutId, w.name AS workoutName, w.startedAt AS startedAt
        FROM workout_set ws
        JOIN workout_exercise we ON ws.workoutExerciseId = we.id
        JOIN workout w ON we.workoutId = w.id
        WHERE we.exerciseId = :exerciseId AND w.endedAt IS NOT NULL AND ws.done = 1
        ORDER BY w.startedAt ASC, we.position ASC, ws.position ASC
        """
    )
    fun observeHistory(exerciseId: Long): Flow<List<HistorySet>>

    @Query(
        """
        SELECT ws.*, w.id AS workoutId, w.name AS workoutName, w.startedAt AS startedAt
        FROM workout_set ws
        JOIN workout_exercise we ON ws.workoutExerciseId = we.id
        JOIN workout w ON we.workoutId = w.id
        WHERE we.exerciseId = :exerciseId AND w.endedAt IS NOT NULL AND ws.done = 1
            AND w.startedAt < :before
        ORDER BY w.startedAt ASC, we.position ASC, ws.position ASC
        """
    )
    suspend fun historyBefore(exerciseId: Long, before: Long): List<HistorySet>

    /** Number of finished workouts that use this exercise. */
    @Query(
        """
        SELECT COUNT(DISTINCT we.workoutId) FROM workout_exercise we
        JOIN workout w ON we.workoutId = w.id
        WHERE we.exerciseId = :exerciseId
        """
    )
    suspend fun usageCount(exerciseId: Long): Int

    /** Sets of the most recent finished workout that contains this exercise, excluding [excludeWorkoutId]. */
    @Query(
        """
        SELECT * FROM workout_set WHERE workoutExerciseId = (
            SELECT we.id FROM workout_exercise we
            JOIN workout w ON we.workoutId = w.id
            WHERE we.exerciseId = :exerciseId AND w.endedAt IS NOT NULL AND w.id != :excludeWorkoutId
            ORDER BY w.startedAt DESC, we.position ASC
            LIMIT 1
        ) ORDER BY position ASC
        """
    )
    suspend fun previousSets(exerciseId: Long, excludeWorkoutId: Long): List<WorkoutSetEntity>
}

@Dao
interface RoutineDao {
    @Transaction
    @Query("SELECT * FROM routine ORDER BY position ASC, createdAt ASC")
    fun observeAll(): Flow<List<RoutineWithExercises>>

    @Transaction
    @Query("SELECT * FROM routine WHERE id = :id")
    suspend fun get(id: Long): RoutineWithExercises?

    @Transaction
    @Query("SELECT * FROM routine ORDER BY position ASC, createdAt ASC")
    suspend fun getAll(): List<RoutineWithExercises>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM routine")
    suspend fun nextPosition(): Int

    @Insert
    suspend fun insertRoutine(routine: RoutineEntity): Long

    @Update
    suspend fun updateRoutine(routine: RoutineEntity)

    @Query("DELETE FROM routine WHERE id = :id")
    suspend fun deleteRoutine(id: Long)

    @Insert
    suspend fun insertExercise(exercise: RoutineExerciseEntity): Long

    @Query("DELETE FROM routine_exercise WHERE routineId = :routineId")
    suspend fun clearExercises(routineId: Long)

    @Insert
    suspend fun insertSets(sets: List<RoutineSetEntity>)
}

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workout WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeActive(): Flow<WorkoutEntity?>

    @Query("SELECT * FROM workout WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActive(): WorkoutEntity?

    @Transaction
    @Query("SELECT * FROM workout WHERE id = :id")
    fun observeFull(id: Long): Flow<WorkoutWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout WHERE id = :id")
    suspend fun getFull(id: Long): WorkoutWithExercises?

    @Transaction
    @Query("SELECT * FROM workout WHERE endedAt IS NOT NULL ORDER BY startedAt DESC")
    fun observeFinished(): Flow<List<WorkoutWithExercises>>

    @Query("SELECT startedAt FROM workout WHERE endedAt IS NOT NULL")
    fun observeFinishedStarts(): Flow<List<Long>>

    /** The routine the latest finished workout came from (workouts without a routine are skipped). */
    @Query("SELECT id FROM workout WHERE endedAt IS NOT NULL")
    suspend fun finishedIds(): List<Long>

    @Query("SELECT id FROM workout WHERE endedAt IS NOT NULL")
    fun observeFinishedIds(): Flow<List<Long>>

    @Query("SELECT routineId FROM workout WHERE endedAt IS NOT NULL AND routineId IS NOT NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeLastRoutineId(): Flow<Long?>

    @Transaction
    @Query("SELECT * FROM workout ORDER BY startedAt ASC")
    suspend fun getAllFull(): List<WorkoutWithExercises>

    @Query("SELECT * FROM workout WHERE id = :id")
    suspend fun get(id: Long): WorkoutEntity?

    @Query("SELECT COUNT(*) FROM workout WHERE endedAt IS NOT NULL AND startedAt < :before")
    suspend fun countFinishedBefore(before: Long): Int

    @Insert
    suspend fun insertWorkout(workout: WorkoutEntity): Long

    @Update
    suspend fun updateWorkout(workout: WorkoutEntity)

    @Query("DELETE FROM workout WHERE id = :id")
    suspend fun deleteWorkout(id: Long)

    @Insert
    suspend fun insertExercise(exercise: WorkoutExerciseEntity): Long

    @Update
    suspend fun updateExercise(exercise: WorkoutExerciseEntity)

    @Update
    suspend fun updateExercises(exercises: List<WorkoutExerciseEntity>)

    @Query("SELECT * FROM workout_exercise WHERE id = :id")
    suspend fun getExercise(id: Long): WorkoutExerciseEntity?

    @Query("SELECT * FROM workout_exercise WHERE workoutId = :workoutId ORDER BY position ASC")
    suspend fun exercisesOf(workoutId: Long): List<WorkoutExerciseEntity>

    @Query("DELETE FROM workout_exercise WHERE id = :id")
    suspend fun deleteExercise(id: Long)

    @Insert
    suspend fun insertSet(set: WorkoutSetEntity): Long

    @Insert
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Update
    suspend fun updateSet(set: WorkoutSetEntity)

    @Update
    suspend fun updateSets(sets: List<WorkoutSetEntity>)

    // Single-column updates, so quick edits to different fields never overwrite each other.
    @Query("UPDATE workout_set SET weightKg = :weightKg WHERE id = :id")
    suspend fun setWeight(id: Long, weightKg: Double?)

    @Query("UPDATE workout_set SET reps = :reps WHERE id = :id")
    suspend fun setReps(id: Long, reps: Int?)

    @Query("UPDATE workout_set SET durationSec = :durationSec WHERE id = :id")
    suspend fun setDuration(id: Long, durationSec: Int?)

    @Query("UPDATE workout_set SET type = :type WHERE id = :id")
    suspend fun setType(id: Long, type: com.ironlog.app.data.model.SetType)

    @Query("UPDATE workout_set SET done = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean)

    @Query("UPDATE workout SET name = :name WHERE id = :id")
    suspend fun setWorkoutName(id: Long, name: String)

    @Query("UPDATE workout SET notes = :notes WHERE id = :id")
    suspend fun setWorkoutNotes(id: Long, notes: String)

    @Query("UPDATE workout_exercise SET notes = :notes WHERE id = :id")
    suspend fun setExerciseNotes(id: Long, notes: String)

    @Query("UPDATE workout_exercise SET restSeconds = :restSeconds WHERE id = :id")
    suspend fun setExerciseRest(id: Long, restSeconds: Int?)

    @Query("SELECT * FROM workout_set WHERE id = :id")
    suspend fun getSet(id: Long): WorkoutSetEntity?

    @Query("SELECT * FROM workout_set WHERE workoutExerciseId = :workoutExerciseId ORDER BY position ASC")
    suspend fun setsOf(workoutExerciseId: Long): List<WorkoutSetEntity>

    /** The exercise's entries in the latest finished workouts, newest first, excluding [excludeWorkoutId]. */
    @Query(
        """
        SELECT we.id AS workoutExerciseId, w.startedAt AS startedAt FROM workout_exercise we
        JOIN workout w ON we.workoutId = w.id
        WHERE we.exerciseId = :exerciseId AND w.endedAt IS NOT NULL AND w.id != :excludeWorkoutId
        ORDER BY w.startedAt DESC, we.position ASC
        LIMIT :limit
        """
    )
    suspend fun recentEntries(exerciseId: Long, excludeWorkoutId: Long, limit: Int): List<ExerciseEntryRef>

    @Query("DELETE FROM workout_set WHERE id = :id")
    suspend fun deleteSet(id: Long)

    @Query(
        """
        DELETE FROM workout_set WHERE done = 0 AND workoutExerciseId IN
            (SELECT id FROM workout_exercise WHERE workoutId = :workoutId)
        """
    )
    suspend fun deleteUndoneSets(workoutId: Long)

    @Query(
        """
        DELETE FROM workout_exercise WHERE workoutId = :workoutId AND id NOT IN
            (SELECT DISTINCT workoutExerciseId FROM workout_set)
        """
    )
    suspend fun deleteEmptyExercises(workoutId: Long)
}

/** Raw table access used by backup and restore. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM exercise") suspend fun exercises(): List<ExerciseEntity>
    @Query("SELECT * FROM routine") suspend fun routines(): List<RoutineEntity>
    @Query("SELECT * FROM routine_exercise") suspend fun routineExercises(): List<RoutineExerciseEntity>
    @Query("SELECT * FROM routine_set") suspend fun routineSets(): List<RoutineSetEntity>
    @Query("SELECT * FROM workout") suspend fun workouts(): List<WorkoutEntity>
    @Query("SELECT * FROM workout_exercise") suspend fun workoutExercises(): List<WorkoutExerciseEntity>
    @Query("SELECT * FROM workout_set") suspend fun workoutSets(): List<WorkoutSetEntity>

    @Insert suspend fun insertExercises(rows: List<ExerciseEntity>)
    @Insert suspend fun insertRoutines(rows: List<RoutineEntity>)
    @Insert suspend fun insertRoutineExercises(rows: List<RoutineExerciseEntity>)
    @Insert suspend fun insertRoutineSets(rows: List<RoutineSetEntity>)
    @Insert suspend fun insertWorkouts(rows: List<WorkoutEntity>)
    @Insert suspend fun insertWorkoutExercises(rows: List<WorkoutExerciseEntity>)
    @Insert suspend fun insertWorkoutSets(rows: List<WorkoutSetEntity>)

    @Query("SELECT * FROM measurement_type") suspend fun measurementTypes(): List<MeasurementTypeEntity>
    @Query("SELECT * FROM measurement") suspend fun measurements(): List<MeasurementEntity>
    @Query("SELECT * FROM progress_photo") suspend fun photos(): List<ProgressPhotoEntity>
    @Query("SELECT * FROM goal") suspend fun goals(): List<GoalEntity>

    @Insert suspend fun insertMeasurementTypes(rows: List<MeasurementTypeEntity>)
    @Insert suspend fun insertMeasurements(rows: List<MeasurementEntity>)
    @Insert suspend fun insertPhotos(rows: List<ProgressPhotoEntity>)
    @Insert suspend fun insertGoals(rows: List<GoalEntity>)

    @Query("DELETE FROM workout") suspend fun clearWorkouts()
    @Query("DELETE FROM routine") suspend fun clearRoutines()
    @Query("DELETE FROM exercise") suspend fun clearExercises()
    @Query("DELETE FROM measurement") suspend fun clearMeasurements()
    @Query("DELETE FROM measurement_type") suspend fun clearMeasurementTypes()
    @Query("DELETE FROM progress_photo") suspend fun clearPhotos()
    @Query("DELETE FROM goal") suspend fun clearGoals()
}

@Dao
interface BodyDao {
    @Query("SELECT * FROM measurement_type ORDER BY position, id")
    fun observeTypes(): Flow<List<MeasurementTypeEntity>>

    @Query("SELECT * FROM measurement_type ORDER BY position, id")
    suspend fun types(): List<MeasurementTypeEntity>

    @Query("SELECT * FROM measurement_type WHERE id = :id")
    fun observeType(id: Long): Flow<MeasurementTypeEntity?>

    @Query("SELECT COALESCE(MAX(position), -1) FROM measurement_type")
    suspend fun maxTypePosition(): Int

    @Insert
    suspend fun insertType(type: MeasurementTypeEntity): Long

    @Update
    suspend fun updateTypes(types: List<MeasurementTypeEntity>)

    @Query("DELETE FROM measurement_type WHERE id = :id")
    suspend fun deleteType(id: Long)

    @Query("SELECT * FROM measurement ORDER BY takenAt, id")
    fun observeMeasurements(): Flow<List<MeasurementEntity>>

    @Query("SELECT * FROM measurement WHERE typeId = :typeId ORDER BY takenAt, id")
    fun observeMeasurements(typeId: Long): Flow<List<MeasurementEntity>>

    @Insert
    suspend fun insertMeasurements(rows: List<MeasurementEntity>)

    @Update
    suspend fun updateMeasurement(row: MeasurementEntity)

    @Query("DELETE FROM measurement WHERE id = :id")
    suspend fun deleteMeasurement(id: Long)

    @Query("SELECT * FROM progress_photo ORDER BY takenAt DESC, id DESC")
    fun observePhotos(): Flow<List<ProgressPhotoEntity>>

    @Query("SELECT * FROM progress_photo WHERE id = :id")
    fun observePhoto(id: Long): Flow<ProgressPhotoEntity?>

    @Query("SELECT * FROM progress_photo WHERE id = :id")
    suspend fun photo(id: Long): ProgressPhotoEntity?

    @Insert
    suspend fun insertPhoto(photo: ProgressPhotoEntity): Long

    @Update
    suspend fun updatePhoto(photo: ProgressPhotoEntity)

    @Query("DELETE FROM progress_photo WHERE id = :id")
    suspend fun deletePhoto(id: Long)
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goal WHERE archived = 0 ORDER BY createdAt, id")
    fun observeAll(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goal WHERE archived = 0 ORDER BY createdAt, id")
    suspend fun all(): List<GoalEntity>

    @Query("SELECT * FROM goal WHERE id = :id")
    suspend fun get(id: Long): GoalEntity?

    @Insert
    suspend fun insert(goal: GoalEntity): Long

    @Update
    suspend fun update(goal: GoalEntity)

    @Delete
    suspend fun delete(goal: GoalEntity)

    /** Hides every weekly goal; there is one at a time. */
    @Query("UPDATE goal SET archived = 1 WHERE kind = 'WEEKLY_WORKOUTS' AND archived = 0")
    suspend fun archiveWeekly()

    @Query("UPDATE goal SET achievedAt = :at WHERE id = :id AND achievedAt IS NULL")
    suspend fun markAchieved(id: Long, at: Long)
}

@Dao
interface CoachDao {
    @Query("SELECT * FROM coach_message ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<CoachMessageEntity>>

    @Query("SELECT * FROM coach_message ORDER BY createdAt ASC, id ASC")
    suspend fun all(): List<CoachMessageEntity>

    @Insert
    suspend fun insert(message: CoachMessageEntity): Long

    @Update
    suspend fun update(message: CoachMessageEntity)

    @Query("SELECT * FROM coach_message WHERE id = :id")
    suspend fun get(id: Long): CoachMessageEntity?

    @Query("DELETE FROM coach_message")
    suspend fun deleteAll()

    @Query("SELECT * FROM coach_message WHERE role = 'model' AND createdAt >= :from")
    suspend fun answersSince(from: Long): List<CoachMessageEntity>
}
