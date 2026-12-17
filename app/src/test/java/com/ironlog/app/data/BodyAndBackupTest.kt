package com.ironlog.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.backup.BackupManager
import com.ironlog.app.data.backup.workoutsCsv
import com.ironlog.app.data.model.DraftSet
import com.ironlog.app.data.model.DraftExercise
import com.ironlog.app.data.model.RoutineDraft
import com.ironlog.app.data.repo.RoutineRepository
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutExerciseWithSets
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.photos.PhotoStore
import com.ironlog.app.data.repo.BodyRepository
import com.ironlog.app.data.repo.ExerciseRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BodyAndBackupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: IronlogDatabase
    private lateinit var store: PhotoStore
    private lateinit var body: BodyRepository
    private lateinit var backup: BackupManager

    @Before fun setUp() = runBlocking {
        db = IronlogDatabase.inMemory(context)
        store = PhotoStore(context)
        store.replaceAll(null)
        body = BodyRepository(db, store)
        backup = BackupManager(db, store, context.cacheDir)
        ExerciseRepository(db).ensureSeeded()
    }

    @After fun tearDown() = db.close()

    private fun jpeg(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 120, 60)) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    @Test fun measurementTypesCanBeAddedMovedAndDeleted() = runBlocking {
        body.addTypes(listOf("Body weight" to "kg", "Left arm" to "cm", "Waist" to "cm"))
        val ids = body.observeTypes().first().map { it.id }
        body.moveType(ids[2], -1)
        assertEquals(listOf("Body weight", "Waist", "Left arm"), body.observeTypes().first().map { it.name })
        body.moveType(ids[0], -1) // already first: nothing happens
        assertEquals("Body weight", body.observeTypes().first().first().name)

        body.log(mapOf(ids[1] to 38.0, ids[2] to 84.5), takenAt = 1_000)
        body.deleteType(ids[1])
        assertEquals(listOf(84.5), body.observeMeasurements().first().map { it.value })
    }

    @Test fun importedPhotosAreScaledDownAndStoredPrivately() = runBlocking {
        val bytes = jpeg(3000, 1000)
        val id = body.addPhoto({ ByteArrayInputStream(bytes) }, fallbackTakenAt = 42)
        val photo = body.observePhoto(id).first()!!
        assertEquals(42, photo.takenAt)
        val file = store.file(photo.fileName)
        assertTrue(file.path.startsWith(context.filesDir.path))
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        assertEquals(PhotoStore.MAX_SIDE, bounds.outWidth)

        body.deletePhoto(photo)
        assertFalse(file.exists())
    }

    @Test fun zipBackupBringsBackMeasurementsAndPhotos() = runBlocking {
        body.addTypes(listOf("Left arm" to "cm"))
        val type = body.observeTypes().first().single()
        body.log(mapOf(type.id to 38.5), takenAt = 1_000)
        val photoId = body.addPhoto({ ByteArrayInputStream(jpeg(400, 600)) })
        val photo = body.observePhoto(photoId).first()!!.copy(pose = "Front", note = "start")
        body.updatePhoto(photo)

        val out = ByteArrayOutputStream()
        val summary = backup.export(out)
        assertEquals(1, summary.photos)

        // Lose everything, then restore.
        body.deletePhoto(photo)
        body.deleteType(type.id)
        backup.import(ByteArrayInputStream(out.toByteArray()))

        val restored = body.observePhotos().first().single()
        assertEquals("Front", restored.pose)
        assertTrue(store.file(restored.fileName).exists())
        assertEquals(38.5, body.observeMeasurements().first().single().value, 0.0)
    }

    @Test fun version1JsonBackupStillRestoresAndGetsSecondaryMuscles() = runBlocking {
        val current = Json.parseToJsonElement(backup.encode(backup.createBackup())).jsonObject
        // Rebuild the file as version 1 wrote it: no new lists, no secondary muscles.
        val v1 = JsonObject(
            current.filterKeys { it !in setOf("measurementTypes", "measurements", "photos") } +
                mapOf(
                    "version" to JsonPrimitive(1),
                    "exercises" to JsonArray(current["exercises"]!!.jsonArray.map { e -> JsonObject(e.jsonObject - "secondaryMuscles") }),
                )
        )
        backup.import(ByteArrayInputStream(v1.toString().toByteArray()))
        val bench = ExerciseRepository(db).observeAll().first().first { it.name == "Bench Press (Barbell)" }
        assertEquals(listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELTS), bench.secondaryMuscles)
    }

    /** Backups from before 0.6.0 have no superset ids. They restore with every exercise on its own. */
    @Test fun backupWithoutSupersetsStillRestores() = runBlocking {
        val bench = ExerciseRepository(db).observeAll().first().first { it.name == "Bench Press (Barbell)" }
        val curl = ExerciseRepository(db).observeAll().first().first { it.name == "Bicep Curl (Dumbbell)" }
        RoutineRepository(db).save(
            RoutineDraft(
                name = "Pair",
                exercises = listOf(
                    DraftExercise(1, bench, supersetId = 1, sets = listOf(DraftSet(10, reps = 5))),
                    DraftExercise(2, curl, supersetId = 1, sets = listOf(DraftSet(20, reps = 10))),
                ),
            )
        )
        val current = Json.parseToJsonElement(backup.encode(backup.createBackup())).jsonObject
        val old = JsonObject(
            current + mapOf(
                "routineExercises" to JsonArray(current["routineExercises"]!!.jsonArray.map { JsonObject(it.jsonObject - "supersetId") }),
            )
        )
        backup.import(ByteArrayInputStream(old.toString().toByteArray()))
        val restored = RoutineRepository(db).observeAll().first().single { it.routine.name == "Pair" }
        assertEquals(listOf<Int?>(null, null), restored.orderedExercises.map { it.routineExercise.supersetId })
    }

    @Test fun backupKeepsFromHealth() = runBlocking {
        body.addTypes(listOf("Body weight" to "kg"))
        val type = body.observeTypes().first().single()
        db.bodyDao().insertMeasurements(listOf(MeasurementEntity(typeId = type.id, value = 80.0, takenAt = 1_000, fromHealth = true)))
        body.log(mapOf(type.id to 81.0), 2_000)
        backup.import(ByteArrayInputStream(backup.encode(backup.createBackup()).toByteArray()))
        assertEquals(listOf(true, false), body.observeMeasurements(type.id).first().sortedBy { it.takenAt }.map { it.fromHealth })
    }

    @Test fun oldBackupWithoutFromHealthRestores() = runBlocking {
        body.addTypes(listOf("Body weight" to "kg"))
        body.log(mapOf(body.observeTypes().first().single().id to 81.0), 2_000)
        val current = Json.parseToJsonElement(backup.encode(backup.createBackup())).jsonObject
        val old = JsonObject(
            current + mapOf(
                "measurements" to JsonArray(current["measurements"]!!.jsonArray.map { JsonObject(it.jsonObject - "fromHealth") }),
            )
        )
        backup.import(ByteArrayInputStream(old.toString().toByteArray()))
        assertEquals(listOf(false), body.observeMeasurements().first().map { it.fromHealth })
    }

    /** Backups from 0.1.0 and 0.2.0 use the old muscle names. They restore with the new ones. */
    @Test fun legacyMuscleNamesRestore() = runBlocking {
        val custom = """{"id":500,"name":"My Row","muscle":"BACK","equipment":"CABLE","type":"WEIGHT_REPS","isCustom":true,"secondaryMuscles":["CORE","SHOULDERS"]}"""
        val bench = """{"id":501,"name":"Bench Press (Barbell)","muscle":"CHEST","equipment":"BARBELL","type":"WEIGHT_REPS","isCustom":false,"secondaryMuscles":["TRICEPS","SHOULDERS"]}"""
        val v1 = """{"format":"ironlog-backup","version":1,"exportedAt":1,"exercises":[$custom,$bench],"routines":[],"routineExercises":[],"routineSets":[],"workouts":[],"workoutExercises":[],"workoutSets":[]}"""
        backup.import(ByteArrayInputStream(v1.toByteArray()))
        val all = ExerciseRepository(db).observeAll().first()
        val row = all.first { it.name == "My Row" }
        assertEquals(MuscleGroup.LATS, row.muscle)
        assertEquals(listOf(MuscleGroup.ABS, MuscleGroup.FRONT_DELTS), row.secondaryMuscles)
        // Built-ins get the new, finer muscles from the library.
        assertEquals(listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELTS), all.first { it.name == "Bench Press (Barbell)" }.secondaryMuscles)
    }

    @Test fun newBackupsWriteNewMuscleNames() = runBlocking {
        ExerciseRepository(db).create("My Row", MuscleGroup.UPPER_BACK, Equipment.CABLE, com.ironlog.app.data.model.ExerciseType.WEIGHT_REPS, listOf(MuscleGroup.REAR_DELTS))
        val text = backup.encode(backup.createBackup())
        assertTrue(text.contains("\"muscle\":\"UPPER_BACK\""))
        assertTrue(text.contains("\"REAR_DELTS\""))
    }

    @Test fun zipEntriesCannotWriteOutsideThePhotoFolder() = runBlocking {
        val json = backup.encode(backup.createBackup())
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json")); zip.write(json.toByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry("photos/../../evil.jpg")); zip.write(byteArrayOf(1, 2, 3)); zip.closeEntry()
            zip.putNextEntry(ZipEntry("../evil2.jpg")); zip.write(byteArrayOf(1, 2, 3)); zip.closeEntry()
        }
        backup.import(ByteArrayInputStream(out.toByteArray()))
        assertFalse(File(context.cacheDir, "evil.jpg").exists())
        assertFalse(File(context.filesDir, "evil.jpg").exists())
        assertFalse(File(context.cacheDir.parentFile, "evil2.jpg").exists())
        assertEquals(0, store.dir.listFiles()!!.size)
    }

    @Test fun csvHasOneRowPerCompletedSetInTheChosenUnit() {
        val exercise = ExerciseEntity(id = 1, name = "Bench, flat", muscle = MuscleGroup.CHEST, equipment = Equipment.BARBELL)
        val workout = WorkoutWithExercises(
            WorkoutEntity(id = 1, name = "Push \"A\"", startedAt = 0, endedAt = 3_600_000),
            listOf(
                WorkoutExerciseWithSets(
                    WorkoutExerciseEntity(id = 1, workoutId = 1, exerciseId = 1, position = 0),
                    exercise,
                    listOf(
                        WorkoutSetEntity(id = 1, workoutExerciseId = 1, position = 0, weightKg = 100.0, reps = 5, done = true),
                        WorkoutSetEntity(id = 2, workoutExerciseId = 1, position = 1, weightKg = 100.0, reps = 3, done = false),
                    ),
                )
            ),
        )
        val lines = workoutsCsv(listOf(workout), WeightUnit.LB, ZoneOffset.UTC).trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].endsWith(",notes,superset"))
        assertEquals("1970-01-01 00:00,\"Push \"\"A\"\"\",\"Bench, flat\",1,Normal,220.46,lb,5,,,", lines[1])
    }

    @Test fun csvNamesSupersetsByLetter() {
        fun ex(id: Long, superset: Int?) = WorkoutExerciseWithSets(
            WorkoutExerciseEntity(id = id, workoutId = 1, exerciseId = id, position = id.toInt(), supersetId = superset),
            ExerciseEntity(id = id, name = "E$id", muscle = MuscleGroup.CHEST, equipment = Equipment.BARBELL),
            listOf(WorkoutSetEntity(id = id, workoutExerciseId = id, position = 0, weightKg = 50.0, reps = 5, done = true)),
        )
        val workout = WorkoutWithExercises(
            WorkoutEntity(id = 1, name = "Pairs", startedAt = 0, endedAt = 3_600_000),
            listOf(ex(1, null), ex(2, 3), ex(3, 3), ex(4, 5), ex(5, 5)),
        )
        val lines = workoutsCsv(listOf(workout), WeightUnit.KG, ZoneOffset.UTC).trim().lines().drop(1)
        assertEquals(listOf("", "A", "A", "B", "B"), lines.map { it.substringAfterLast(',') })
    }
}
