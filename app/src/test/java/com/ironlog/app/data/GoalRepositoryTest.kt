package com.ironlog.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.backup.BackupManager
import com.ironlog.app.data.db.GoalEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.model.GoalKind
import com.ironlog.app.data.photos.PhotoStore
import com.ironlog.app.data.repo.BodyRepository
import com.ironlog.app.data.repo.ExerciseRepository
import com.ironlog.app.data.repo.GoalRepository
import com.ironlog.app.data.repo.WorkoutRepository
import com.ironlog.app.domain.RecordKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class GoalRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: IronlogDatabase
    private var now = 1_765_700_000_000L // 2025-12-14
    private lateinit var exercises: ExerciseRepository
    private lateinit var workouts: WorkoutRepository
    private lateinit var body: BodyRepository
    private lateinit var goals: GoalRepository

    @Before fun setUp() = runBlocking {
        db = IronlogDatabase.inMemory(context)
        exercises = ExerciseRepository(db)
        workouts = WorkoutRepository(db) { now }
        body = BodyRepository(db, PhotoStore(context))
        goals = GoalRepository(db, clock = { now }, zone = ZoneOffset.UTC)
        exercises.ensureSeeded()
    }

    @After fun tearDown() = db.close()

    private suspend fun benchId() = exercises.observeAll().first().first { it.name == "Bench Press (Barbell)" }.id

    private suspend fun logBench(weight: Double, reps: Int) {
        val id = workouts.startEmpty()
        workouts.addExercises(id, listOf(benchId()))
        val set = workouts.getFull(id)!!.orderedExercises.single().orderedSets.first()
        workouts.updateSet(set.copy(weightKg = weight, reps = reps, done = true))
        now += 3_600_000
        workouts.finish(id)
    }

    @Test fun liftGoalReachedOnce() = runBlocking {
        logBench(90.0, 5)
        goals.save(GoalEntity(kind = GoalKind.LIFT, exerciseId = benchId(), recordKind = RecordKind.HEAVIEST, target = 100.0, startValue = 90.0, createdAt = now))
        assertEquals(emptyList<GoalEntity>(), goals.checkAchievements(now))
        val before = goals.observeProgress().first().single()
        assertEquals(90.0, before.current!!, 0.0)
        assertEquals("Bench Press (Barbell)", before.subject)

        logBench(100.0, 1)
        val reached = goals.checkAchievements(now)
        assertEquals(1, reached.size)
        assertEquals(now, reached.single().achievedAt)
        assertEquals(emptyList<GoalEntity>(), goals.checkAchievements(now + 1000))
        assertTrue(goals.observeProgress().first().single().reached)
    }

    @Test fun measurementGoalReachedAfterLogging() = runBlocking {
        body.addTypes(listOf("Waist" to "cm"))
        val waist = body.observeTypes().first().single()
        body.log(mapOf(waist.id to 90.0), takenAt = now)
        goals.save(GoalEntity(kind = GoalKind.MEASUREMENT, measurementTypeId = waist.id, target = 85.0, startValue = 90.0, createdAt = now))
        now += 86_400_000
        body.log(mapOf(waist.id to 86.0), takenAt = now)
        assertEquals(emptyList<GoalEntity>(), goals.checkAchievements(now))
        assertEquals(0.8f, goals.observeProgress().first().single().fraction, 1e-6f)
        body.log(mapOf(waist.id to 84.5), takenAt = now + 1)
        assertEquals(1, goals.checkAchievements(now + 1).size)
    }

    @Test fun deletingExerciseDeletesGoal() = runBlocking {
        val bench = exercises.get(benchId())!!
        goals.save(GoalEntity(kind = GoalKind.LIFT, exerciseId = bench.id, recordKind = RecordKind.HEAVIEST, target = 100.0, createdAt = now))
        body.addTypes(listOf("Waist" to "cm"))
        val waist = body.observeTypes().first().single()
        goals.save(GoalEntity(kind = GoalKind.MEASUREMENT, measurementTypeId = waist.id, target = 80.0, startValue = 90.0, createdAt = now))
        assertEquals(2, goals.observeProgress().first().size)

        exercises.delete(bench)
        body.deleteType(waist.id)
        assertEquals(emptyList<Any>(), goals.observeProgress().first())
    }

    @Test fun aNewWeeklyGoalReplacesTheOldOne() = runBlocking {
        goals.save(GoalEntity(kind = GoalKind.WEEKLY_WORKOUTS, target = 3.0, createdAt = now))
        logBench(80.0, 5)
        goals.save(GoalEntity(kind = GoalKind.WEEKLY_WORKOUTS, target = 4.0, createdAt = now))
        val weekly = goals.observeProgress().first().single()
        assertEquals(4.0, weekly.goal.target, 0.0)
        assertEquals(1.0, weekly.current!!, 0.0)
        assertEquals(emptyList<GoalEntity>(), goals.checkAchievements(now)) // weekly goals are never "achieved"
    }

    @Test fun goalsSurviveABackup() = runBlocking {
        goals.save(GoalEntity(kind = GoalKind.LIFT, exerciseId = benchId(), recordKind = RecordKind.ONE_REP_MAX, target = 120.0, createdAt = now))
        val backup = BackupManager(db, PhotoStore(context), context.cacheDir)
        val json = backup.encode(backup.createBackup())
        goals.delete(goals.observeProgress().first().single().goal)
        backup.import(ByteArrayInputStream(json.toByteArray()))
        assertEquals(RecordKind.ONE_REP_MAX, goals.observeProgress().first().single().goal.recordKind)
    }
}
