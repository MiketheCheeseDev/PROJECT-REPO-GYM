package com.ironlog.app.data.backup

import androidx.room.withTransaction
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.RoutineEntity
import com.ironlog.app.data.db.RoutineExerciseEntity
import com.ironlog.app.data.db.RoutineSetEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutSetEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

@Serializable
data class Backup(
    val format: String = FORMAT,
    val version: Int = 1,
    val exportedAt: Long,
    val exercises: List<ExerciseEntity>,
    val routines: List<RoutineEntity>,
    val routineExercises: List<RoutineExerciseEntity>,
    val routineSets: List<RoutineSetEntity>,
    val workouts: List<WorkoutEntity>,
    val workoutExercises: List<WorkoutExerciseEntity>,
    val workoutSets: List<WorkoutSetEntity>,
) {
    companion object {
        const val FORMAT = "ironlog-backup"
    }
}

data class BackupSummary(val exercises: Int, val routines: Int, val workouts: Int)

class BackupException(message: String) : Exception(message)

/** Writes all data to a JSON file and restores it. Restoring replaces everything in the app. */
class BackupManager(private val db: IronlogDatabase) {
    private val dao = db.backupDao()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    suspend fun createBackup(now: Long = System.currentTimeMillis()): Backup = db.withTransaction {
        Backup(
            exportedAt = now,
            exercises = dao.exercises(),
            routines = dao.routines(),
            routineExercises = dao.routineExercises(),
            routineSets = dao.routineSets(),
            workouts = dao.workouts(),
            workoutExercises = dao.workoutExercises(),
            workoutSets = dao.workoutSets(),
        )
    }

    fun encode(backup: Backup): String = json.encodeToString(Backup.serializer(), backup)

    fun decode(text: String): Backup {
        val backup = try {
            json.decodeFromString(Backup.serializer(), text)
        } catch (e: Exception) {
            throw BackupException("This file is not an Ironlog backup.")
        }
        if (backup.format != Backup.FORMAT) throw BackupException("This file is not an Ironlog backup.")
        return backup
    }

    suspend fun export(output: OutputStream): BackupSummary {
        val backup = createBackup()
        output.bufferedWriter().use { it.write(encode(backup)) }
        return BackupSummary(backup.exercises.size, backup.routines.size, backup.workouts.size)
    }

    suspend fun import(input: InputStream): BackupSummary {
        val text = input.bufferedReader().use { it.readText() }
        val backup = decode(text)
        restore(backup)
        return BackupSummary(backup.exercises.size, backup.routines.size, backup.workouts.size)
    }

    suspend fun restore(backup: Backup) = db.withTransaction {
        dao.clearWorkouts()
        dao.clearRoutines()
        dao.clearExercises()
        dao.insertExercises(backup.exercises)
        dao.insertRoutines(backup.routines)
        dao.insertRoutineExercises(backup.routineExercises)
        dao.insertRoutineSets(backup.routineSets)
        dao.insertWorkouts(backup.workouts)
        dao.insertWorkoutExercises(backup.workoutExercises)
        dao.insertWorkoutSets(backup.workoutSets)
    }
}
