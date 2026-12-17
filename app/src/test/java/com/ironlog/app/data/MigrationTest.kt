package com.ironlog.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.photos.PhotoStore
import com.ironlog.app.data.repo.BodyRepository
import com.ironlog.app.data.repo.ExerciseRepository
import com.ironlog.app.data.repo.WorkoutRepository
import com.ironlog.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The owner's phone has an older database with real workouts. Every upgrade must keep all of it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), IronlogDatabase::class.java)

    @Test fun version1DataSurvivesTheUpgrade() {
        helper.createDatabase(dbName, 1).apply {
            execSQL("INSERT INTO exercise (id, name, muscle, equipment, type, isCustom, restSeconds, notes) VALUES (1, 'Bench Press (Barbell)', 'CHEST', 'BARBELL', 'WEIGHT_REPS', 0, NULL, '')")
            execSQL("INSERT INTO exercise (id, name, muscle, equipment, type, isCustom, restSeconds, notes) VALUES (2, 'My Press', 'CHEST', 'MACHINE', 'WEIGHT_REPS', 1, 120, 'seat 4')")
            execSQL("INSERT INTO workout (id, name, notes, startedAt, endedAt, routineId) VALUES (1, 'Morning workout', '', 1000, 3601000, NULL)")
            execSQL("INSERT INTO workout_exercise (id, workoutId, exerciseId, position, notes, restSeconds) VALUES (1, 1, 1, 0, '', NULL)")
            execSQL("INSERT INTO workout_set (id, workoutExerciseId, position, type, weightKg, reps, durationSec, done) VALUES (1, 1, 0, 'NORMAL', 100.0, 5, NULL, 1)")
            close()
        }

        // Applies the auto-migration and checks the result matches the exported version 2 schema.
        helper.runMigrationsAndValidate(dbName, 2, true).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = IronlogDatabase.create(context, dbName)
        runBlocking {
            val workout = WorkoutRepository(db).observeFinished().first().single()
            assertEquals("Morning workout", workout.workout.name)
            val set = workout.exercises.single().sets.single()
            assertEquals(100.0, set.weightKg!!, 0.0)
            assertEquals(5, set.reps)

            val exercises = ExerciseRepository(db)
            val custom = exercises.get(2)!!
            assertEquals(120, custom.restSeconds)
            assertEquals("seat 4", custom.notes)
            assertEquals(emptyList<MuscleGroup>(), exercises.get(1)!!.secondaryMuscles)

            // The one-time seed update re-tags built-in exercises only.
            exercises.retagBuiltIns()
            assertEquals(listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELTS), exercises.get(1)!!.secondaryMuscles)
            assertEquals(emptyList<MuscleGroup>(), exercises.get(2)!!.secondaryMuscles)

            // The new tables work.
            val body = BodyRepository(db, PhotoStore(context))
            body.addTypes(listOf("Left arm" to "cm"))
            val type = body.observeTypes().first().single()
            body.log(mapOf(type.id to 38.5), takenAt = 5000)
            assertEquals(38.5, body.observeMeasurements(type.id).first().single().value, 0.0)
        }
        db.close()
    }

    /** Version 3 renames three muscles. A custom exercise tagged with them must keep its meaning. */
    @Test fun migrates2to3MapsOldMuscleNames() {
        helper.createDatabase(dbName, 2).apply {
            execSQL("INSERT INTO exercise (id, name, muscle, equipment, type, isCustom, restSeconds, notes, secondaryMuscles) VALUES (1, 'Bench Press (Barbell)', 'CHEST', 'BARBELL', 'WEIGHT_REPS', 0, NULL, '', 'TRICEPS,SHOULDERS')")
            execSQL("INSERT INTO exercise (id, name, muscle, equipment, type, isCustom, restSeconds, notes, secondaryMuscles) VALUES (2, 'My Row', 'BACK', 'CABLE', 'WEIGHT_REPS', 1, NULL, '', 'SHOULDERS,CORE')")
            execSQL("INSERT INTO exercise (id, name, muscle, equipment, type, isCustom, restSeconds, notes, secondaryMuscles) VALUES (3, 'My Plank', 'CORE', 'BODYWEIGHT', 'DURATION', 1, NULL, '', '')")
            close()
        }

        helper.runMigrationsAndValidate(dbName, 3, true, IronlogDatabase.MIGRATION_2_3).close()

        val db = IronlogDatabase.create(ApplicationProvider.getApplicationContext(), dbName)
        runBlocking {
            val exercises = ExerciseRepository(db)
            val row = exercises.get(2)!!
            assertEquals(MuscleGroup.LATS, row.muscle)
            assertEquals(listOf(MuscleGroup.FRONT_DELTS, MuscleGroup.ABS), row.secondaryMuscles)
            assertEquals(MuscleGroup.ABS, exercises.get(3)!!.muscle)
            assertEquals(emptyList<MuscleGroup>(), exercises.get(3)!!.secondaryMuscles)
            assertEquals(listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELTS), exercises.get(1)!!.secondaryMuscles)
        }
        db.close()
    }

    /** Version 4 adds the coach's conversation table and touches nothing else. */
    @Test fun version3DataSurvivesAndCoachTableExists() {
        helper.createDatabase(dbName, 3).apply {
            execSQL("INSERT INTO workout (id, name, notes, startedAt, endedAt, routineId) VALUES (1, 'Morning workout', '', 1000, 3601000, NULL)")
            close()
        }

        helper.runMigrationsAndValidate(dbName, 4, true, IronlogDatabase.MIGRATION_3_4).apply {
            execSQL("INSERT INTO coach_message (role, text, createdAt, inputTokens, outputTokens) VALUES ('user', 'Hi', 1, NULL, NULL)")
            query("SELECT name FROM workout").use { assertEquals(true, it.moveToFirst()); assertEquals("Morning workout", it.getString(0)) }
            query("SELECT COUNT(*) FROM coach_message").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
            close()
        }
    }

    /** Version 5 adds the superset columns; existing exercises stay outside supersets. */
    @Test fun version4DataSurvivesAndSupersetColumnsExist() {
        helper.createDatabase(dbName, 4).apply {
            execSQL("INSERT INTO routine (id, name, notes, position, createdAt) VALUES (1, 'Push', '', 0, 1)")
            execSQL("INSERT INTO routine_exercise (id, routineId, exerciseId, position, notes, restSeconds) VALUES (1, 1, 1, 0, '', NULL)")
            execSQL("INSERT INTO workout (id, name, notes, startedAt, endedAt, routineId) VALUES (1, 'Push', '', 1000, 2000, 1)")
            execSQL("INSERT INTO workout_exercise (id, workoutId, exerciseId, position, notes, restSeconds) VALUES (1, 1, 1, 0, '', NULL)")
            close()
        }

        helper.runMigrationsAndValidate(dbName, 5, true, IronlogDatabase.MIGRATION_4_5).apply {
            query("SELECT supersetId FROM routine_exercise").use { assertEquals(true, it.moveToFirst()); assertEquals(true, it.isNull(0)) }
            query("SELECT supersetId FROM workout_exercise").use { assertEquals(true, it.moveToFirst()); assertEquals(true, it.isNull(0)) }
            close()
        }
    }

    @Test fun version5DataSurvivesAndFromHealthIsFalse() {
        helper.createDatabase(dbName, 5).apply {
            execSQL("INSERT INTO measurement_type (id, name, unit, position) VALUES (1, 'Body weight', 'kg', 0)")
            execSQL("INSERT INTO measurement (id, typeId, value, takenAt) VALUES (1, 1, 80.5, 1000)")
            close()
        }

        helper.runMigrationsAndValidate(dbName, 6, true, IronlogDatabase.MIGRATION_5_6).apply {
            query("SELECT value, fromHealth FROM measurement").use {
                assertEquals(true, it.moveToFirst())
                assertEquals(80.5, it.getDouble(0), 0.0)
                assertEquals(0, it.getInt(1))
            }
            close()
        }
    }

    @Test fun version6DataSurvivesAndRoutinesIsNull() {
        helper.createDatabase(dbName, 6).apply {
            execSQL("INSERT INTO coach_message (id, role, text, createdAt) VALUES (1, 'model', 'Hi', 1000)")
            close()
        }

        helper.runMigrationsAndValidate(dbName, 7, true, IronlogDatabase.MIGRATION_6_7).apply {
            query("SELECT text, routines FROM coach_message").use {
                assertEquals(true, it.moveToFirst())
                assertEquals("Hi", it.getString(0))
                assertEquals(true, it.isNull(1))
            }
            close()
        }
    }

    /** Seed version 3 gives built-in exercises their finer muscles and leaves custom ones alone. */
    @Test fun seedVersion3RetagsBuiltInsOnly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = IronlogDatabase.inMemory(context)
        runBlocking {
            db.openHelper.writableDatabase.apply {
                execSQL("INSERT INTO exercise (id, name, muscle, equipment, type, isCustom, restSeconds, notes, secondaryMuscles) VALUES (1, 'Lat Pulldown (Cable)', 'LATS', 'CABLE', 'WEIGHT_REPS', 0, NULL, '', 'BICEPS')")
                execSQL("INSERT INTO exercise (id, name, muscle, equipment, type, isCustom, restSeconds, notes, secondaryMuscles) VALUES (2, 'Shrug (Barbell)', 'LATS', 'BARBELL', 'WEIGHT_REPS', 0, NULL, '', 'FOREARMS')")
                execSQL("INSERT INTO exercise (id, name, muscle, equipment, type, isCustom, restSeconds, notes, secondaryMuscles) VALUES (3, 'Shrug (Barbell)', 'LATS', 'DUMBBELL', 'WEIGHT_REPS', 1, NULL, '', 'FRONT_DELTS')")
            }
            val settings = SettingsRepository(context)
            settings.setSeedVersion(2)
            val exercises = ExerciseRepository(db)
            exercises.applySeedUpdates(settings)

            assertEquals(MuscleGroup.LATS, exercises.get(1)!!.muscle)
            assertEquals(listOf(MuscleGroup.BICEPS, MuscleGroup.UPPER_BACK), exercises.get(1)!!.secondaryMuscles)
            assertEquals(MuscleGroup.TRAPS, exercises.get(2)!!.muscle)
            val custom = exercises.get(3)!!
            assertEquals(MuscleGroup.LATS, custom.muscle)
            assertEquals(listOf(MuscleGroup.FRONT_DELTS), custom.secondaryMuscles)
            assertEquals(3, settings.seedVersion())
        }
        db.close()
    }

    /** A value no version knows (a newer app's muscle, a damaged row) reads as Other, never a crash. */
    @Test fun unknownMuscleNamesReadAsOther() {
        val db = IronlogDatabase.inMemory(ApplicationProvider.getApplicationContext())
        runBlocking {
            db.openHelper.writableDatabase.execSQL("INSERT INTO exercise (id, name, muscle, equipment, type, isCustom, restSeconds, notes, secondaryMuscles) VALUES (1, 'Odd', 'NECK', 'OTHER', 'WEIGHT_REPS', 1, NULL, '', 'NECK,BICEPS')")
            val odd = ExerciseRepository(db).get(1)!!
            assertEquals(MuscleGroup.OTHER, odd.muscle)
            assertEquals(listOf(MuscleGroup.BICEPS), odd.secondaryMuscles)
        }
        db.close()
    }
}
