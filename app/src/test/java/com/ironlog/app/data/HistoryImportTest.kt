package com.ironlog.app.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.backup.HistoryImporter
import com.ironlog.app.data.backup.ImportSource
import com.ironlog.app.data.backup.ImportedExercise
import com.ironlog.app.data.backup.ImportedHistory
import com.ironlog.app.data.backup.ImportedSet
import com.ironlog.app.data.backup.ImportedWorkout
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.repo.ExerciseRepository
import com.ironlog.app.data.repo.WorkoutRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Writing an imported history: matched exercises, new ones for the rest, nothing twice. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class HistoryImportTest {
    private lateinit var db: IronlogDatabase
    private lateinit var exercises: ExerciseRepository
    private lateinit var workouts: WorkoutRepository
    private lateinit var importer: HistoryImporter

    @Before fun setUp() = runBlocking {
        db = IronlogDatabase.inMemory(ApplicationProvider.getApplicationContext())
        exercises = ExerciseRepository(db)
        workouts = WorkoutRepository(db) { 1_800_000_000_000L }
        importer = HistoryImporter(db)
        exercises.ensureSeeded()
    }

    @After fun tearDown() = db.close()

    private val day = 86_400_000L
    private val start = 1_711_439_100_000L // 26 Mar 2024

    private fun s(kg: Double?, reps: Int?, type: SetType = SetType.NORMAL, sec: Int? = null) = ImportedSet(type, kg, reps, sec)

    private val history = ImportedHistory(
        ImportSource.HEVY,
        listOf(
            ImportedWorkout(
                "Push Day", start, start + 65 * 60_000L, "Felt strong",
                listOf(
                    ImportedExercise("bench press (barbell)", "Pause", null, listOf(s(40.0, 10, SetType.WARMUP), s(80.0, 8))),
                    ImportedExercise("Zercher Carry (Kettlebell)", "", 3, listOf(s(24.0, 20))),
                    ImportedExercise("Plank", "", 3, listOf(s(null, null, sec = 60))),
                    ImportedExercise("Wall Sit Hold", "", null, listOf(s(null, null, sec = 45))),
                ),
            ),
            ImportedWorkout("Legs", start + 2 * day, start + 2 * day + 3_600_000L, "", listOf(ImportedExercise("Squat (Barbell)", "", null, listOf(s(100.0, 5))))),
        ),
    )

    @Test fun previewCountsWhatWillBeWritten() = runBlocking {
        val p = importer.preview(history)
        assertEquals(2, p.workouts)
        assertEquals(6, p.sets)
        assertEquals(listOf("Zercher Carry (Kettlebell)", "Wall Sit Hold"), p.newExercises)
        assertEquals(0, p.alreadyHere)
        assertEquals(start, p.from)
        assertEquals(start + 2 * day, p.to)
    }

    @Test fun importWritesFinishedWorkoutsWithTheirSets() = runBlocking {
        assertEquals(2, importer.import(history))
        val done = workouts.observeFinished().first().sortedBy { it.workout.startedAt }
        assertEquals(listOf("Push Day", "Legs"), done.map { it.workout.name })
        val push = done[0]
        assertEquals(start + 65 * 60_000L, push.workout.endedAt)
        assertEquals("Felt strong", push.workout.notes)
        val ex = push.orderedExercises
        assertEquals(listOf("Bench Press (Barbell)", "Zercher Carry (Kettlebell)", "Plank", "Wall Sit Hold"), ex.map { it.exercise.name })
        assertEquals("Pause", ex[0].workoutExercise.notes)
        assertEquals(listOf(SetType.WARMUP, SetType.NORMAL), ex[0].orderedSets.map { it.type })
        assertTrue("imported sets are done", ex.all { e -> e.sets.all { it.done } })
        assertEquals("Zercher carry and plank are a superset", listOf(null, 1, 1, null), ex.map { it.workoutExercise.supersetId })
        val zercher = ex[1].exercise
        assertTrue(zercher.isCustom)
        assertEquals(Equipment.KETTLEBELL, zercher.equipment)
        assertEquals(MuscleGroup.OTHER, zercher.muscle)
        assertEquals(ExerciseType.WEIGHT_REPS, zercher.type)
        assertEquals(ExerciseType.DURATION, ex[3].exercise.type)
        assertEquals(Equipment.OTHER, ex[3].exercise.equipment)
    }

    @Test fun importingTheSameFileTwiceAddsNothing() = runBlocking {
        importer.import(history)
        val customs = exercises.observeAll().first().count { it.isCustom }
        assertEquals(2, importer.preview(history).alreadyHere)
        assertEquals(0, importer.import(history))
        assertEquals(2, workouts.observeFinished().first().size)
        assertEquals(customs, exercises.observeAll().first().count { it.isCustom })
    }
}
