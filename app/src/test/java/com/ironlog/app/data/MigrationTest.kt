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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The owner's phone has a version 1 database with real workouts. Version 2 must keep all of it. */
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
        val db = Room.databaseBuilder(context, IronlogDatabase::class.java, dbName).build()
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

            // The one-time seed update fills built-in exercises only.
            exercises.fillSecondaryMuscles()
            assertEquals(listOf(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS), exercises.get(1)!!.secondaryMuscles)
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
}
