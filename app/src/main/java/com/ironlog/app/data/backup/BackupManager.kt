package com.ironlog.app.data.backup

import androidx.room.withTransaction
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.GoalEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.db.ProgressPhotoEntity
import com.ironlog.app.data.db.RoutineEntity
import com.ironlog.app.data.db.RoutineExerciseEntity
import com.ironlog.app.data.db.RoutineSetEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.photos.PhotoStore
import com.ironlog.app.data.repo.ExerciseRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class Backup(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: Long,
    val exercises: List<ExerciseEntity>,
    val routines: List<RoutineEntity>,
    val routineExercises: List<RoutineExerciseEntity>,
    val routineSets: List<RoutineSetEntity>,
    val workouts: List<WorkoutEntity>,
    val workoutExercises: List<WorkoutExerciseEntity>,
    val workoutSets: List<WorkoutSetEntity>,
    // Version 2. Missing in version 1 files, so they default to empty.
    val measurementTypes: List<MeasurementTypeEntity> = emptyList(),
    val measurements: List<MeasurementEntity> = emptyList(),
    val photos: List<ProgressPhotoEntity> = emptyList(),
    // Version 3.
    val goals: List<GoalEntity> = emptyList(),
) {
    companion object {
        const val FORMAT = "ironlog-backup"
        const val VERSION = 3
    }
}

data class BackupSummary(val exercises: Int, val routines: Int, val workouts: Int, val measurements: Int, val photos: Int)

class BackupException(message: String) : Exception(message)

/**
 * Saves everything to one file and restores it. The file is a zip with `backup.json` and the
 * progress photos under `photos/`. Restoring replaces everything in the app. Old `.json` backups
 * (version 1, no photos) still restore.
 */
class BackupManager(
    private val db: IronlogDatabase,
    private val photos: PhotoStore,
    private val workDir: File,
) {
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
            measurementTypes = dao.measurementTypes(),
            measurements = dao.measurements(),
            photos = dao.photos(),
            goals = dao.goals(),
        )
    }

    fun encode(backup: Backup): String = json.encodeToString(Backup.serializer(), backup)

    fun decode(text: String): Backup {
        val backup = try {
            json.decodeFromString(Backup.serializer(), text)
        } catch (e: Exception) {
            throw BackupException(NOT_A_BACKUP)
        }
        if (backup.format != Backup.FORMAT) throw BackupException(NOT_A_BACKUP)
        if (backup.version > Backup.VERSION) throw BackupException("This backup is from a newer Ironlog. Update the app first.")
        return backup
    }

    suspend fun export(output: OutputStream): BackupSummary {
        val backup = createBackup()
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_ENTRY))
            zip.write(encode(backup).toByteArray())
            zip.closeEntry()
            // JPEGs do not shrink, so they are stored as they are.
            zip.setLevel(Deflater.NO_COMPRESSION)
            backup.photos.forEach { photo ->
                val file = photos.file(photo.fileName)
                if (file.exists()) {
                    zip.putNextEntry(ZipEntry(PHOTO_PREFIX + photo.fileName))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        return summaryOf(backup)
    }

    suspend fun import(input: InputStream): BackupSummary {
        val stream = BufferedInputStream(input)
        stream.mark(4)
        val isZip = stream.read() == 'P'.code && stream.read() == 'K'.code
        stream.reset()
        if (!isZip) {
            val backup = decode(stream.bufferedReader().use { it.readText() })
            restore(backup, stagedPhotos = null)
            return summaryOf(backup)
        }

        val staging = File(workDir, "restore-${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            var text: String? = null
            ZipInputStream(stream).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    when {
                        entry.isDirectory -> Unit
                        name == JSON_ENTRY -> text = zip.readBytes().decodeToString()
                        name.startsWith(PHOTO_PREFIX) -> {
                            // Only plain file names, so an entry can never write outside the folder.
                            val fileName = name.removePrefix(PHOTO_PREFIX)
                            if (SAFE_NAME.matches(fileName)) File(staging, fileName).outputStream().use { zip.copyTo(it) }
                        }
                    }
                }
            }
            val backup = decode(text ?: throw BackupException(NOT_A_BACKUP))
            restore(backup, staging)
            return summaryOf(backup)
        } finally {
            staging.deleteRecursively()
        }
    }

    /**
     * Replaces everything with [backup]. Photo rows are kept only when their file is among
     * [stagedPhotos]; the photo files are swapped in after the database restore succeeded.
     */
    suspend fun restore(backup: Backup, stagedPhotos: File?) {
        val photoRows = if (stagedPhotos == null) emptyList() else backup.photos.filter { File(stagedPhotos, it.fileName).exists() }
        db.withTransaction {
            dao.clearWorkouts()
            dao.clearRoutines()
            dao.clearExercises()
            dao.clearMeasurements()
            dao.clearMeasurementTypes()
            dao.clearPhotos()
            dao.clearGoals()
            dao.insertExercises(backup.exercises)
            dao.insertRoutines(backup.routines)
            dao.insertRoutineExercises(backup.routineExercises)
            dao.insertRoutineSets(backup.routineSets)
            dao.insertWorkouts(backup.workouts)
            dao.insertWorkoutExercises(backup.workoutExercises)
            dao.insertWorkoutSets(backup.workoutSets)
            dao.insertMeasurementTypes(backup.measurementTypes)
            dao.insertMeasurements(backup.measurements)
            dao.insertPhotos(photoRows)
            dao.insertGoals(backup.goals)
        }
        photos.replaceAll(stagedPhotos)
        // Older backups have no or coarser muscles; give the built-in exercises the current ones.
        if (backup.version < 3) ExerciseRepository(db).retagBuiltIns()
    }

    private fun summaryOf(b: Backup) =
        BackupSummary(b.exercises.size, b.routines.size, b.workouts.size, b.measurements.size, b.photos.size)

    private companion object {
        const val JSON_ENTRY = "backup.json"
        const val PHOTO_PREFIX = "photos/"
        const val NOT_A_BACKUP = "This file is not an Ironlog backup."
        val SAFE_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")
    }
}
