package com.ironlog.app.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.backup.BackupManager
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.model.DraftExercise
import com.ironlog.app.data.model.DraftSet
import com.ironlog.app.data.model.RoutineDraft
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.photos.PhotoStore
import com.ironlog.app.data.repo.ExerciseRepository
import com.ironlog.app.data.repo.RoutineRepository
import com.ironlog.app.data.repo.WorkoutRepository
import com.ironlog.app.domain.RecordKind
import com.ironlog.app.widget.LaunchRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WorkoutFlowTest {
    private lateinit var db: IronlogDatabase
    private var now = 1_700_000_000_000L
    private lateinit var exercises: ExerciseRepository
    private lateinit var workouts: WorkoutRepository
    private lateinit var routines: RoutineRepository

    @Before fun setUp() = runBlocking {
        db = IronlogDatabase.inMemory(ApplicationProvider.getApplicationContext())
        exercises = ExerciseRepository(db)
        workouts = WorkoutRepository(db) { now }
        routines = RoutineRepository(db)
        exercises.ensureSeeded()
    }

    @After fun tearDown() = db.close()

    private suspend fun bench() = exercises.observeAll().first().first { it.name == "Bench Press (Barbell)" }

    /** Logs a finished workout with the given (weight, reps) sets for bench press. */
    private suspend fun logBench(vararg sets: Pair<Double, Int>): Long {
        val id = workouts.startEmpty()
        workouts.addExercises(id, listOf(bench().id))
        val we = workouts.getFull(id)!!.orderedExercises.single()
        // first set already exists
        repeat(sets.size - we.sets.size) { workouts.addSet(we.workoutExercise.id) }
        val rows = workouts.getFull(id)!!.orderedExercises.single().orderedSets
        rows.zip(sets).forEach { (row, s) ->
            workouts.updateSet(row.copy(weightKg = s.first, reps = s.second, done = true))
        }
        now += 3_600_000
        workouts.finish(id)
        now += 86_400_000
        return id
    }

    @Test fun seedingHappensOnce() = runBlocking {
        val count = exercises.observeAll().first().size
        exercises.ensureSeeded()
        assertEquals(count, exercises.observeAll().first().size)
        assertTrue(count > 80)
    }

    @Test fun usageCountsFinishedWorkoutsOnly() = runBlocking {
        val first = now
        logBench(100.0 to 5)
        val second = now
        logBench(100.0 to 5)
        // A running workout does not count yet.
        val running = workouts.startEmpty()
        workouts.addExercises(running, listOf(bench().id))

        val use = exercises.observeUsage().first().single()
        assertEquals(bench().id, use.exerciseId)
        assertEquals(2, use.sessions)
        assertEquals(second, use.lastUsed)
        assertTrue(second > first)
    }

    @Test fun onlyOneActiveWorkout() = runBlocking {
        val a = workouts.startEmpty()
        val b = workouts.startEmpty()
        assertEquals(a, b)
        assertEquals(a, workouts.getActive()?.id)
    }

    @Test fun finishRemovesUndoneSetsAndEmptyExercises() = runBlocking {
        val id = workouts.startEmpty()
        val all = exercises.observeAll().first()
        workouts.addExercises(id, listOf(all[0].id, all[1].id))
        val first = workouts.getFull(id)!!.orderedExercises[0]
        workouts.addSet(first.workoutExercise.id)
        val firstSets = workouts.getFull(id)!!.orderedExercises[0].orderedSets
        workouts.updateSet(firstSets[0].copy(weightKg = 50.0, reps = 10, done = true))

        assertTrue(workouts.hasCompletedSets(id))
        workouts.finish(id)

        val done = workouts.getFull(id)!!
        assertNotNull(done.workout.endedAt)
        assertEquals(1, done.exercises.size)
        assertEquals(1, done.exercises.single().sets.size)
        assertNull(workouts.getActive())
    }

    @Test fun newExerciseGetsAsManySetsAsLastTime() = runBlocking {
        logBench(60.0 to 10, 80.0 to 5, 80.0 to 5)
        val id = workouts.startEmpty()
        workouts.addExercises(id, listOf(bench().id))
        val sets = workouts.getFull(id)!!.orderedExercises.single().sets
        assertEquals(3, sets.size)
        assertTrue(sets.all { it.weightKg == null && !it.done })

        val previous = workouts.previousSets(bench().id, id)
        assertEquals(listOf(60.0, 80.0, 80.0), previous.map { it.weightKg })
    }

    @Test fun recordsAreFoundAgainstEarlierWorkouts() = runBlocking {
        logBench(80.0 to 5)
        val second = logBench(85.0 to 3)
        val records = workouts.newRecordsIn(workouts.getFull(second)!!)
        assertTrue(records.any { it.kind == RecordKind.HEAVIEST })

        val first = workouts.observeFinished().first().last()
        assertTrue(workouts.newRecordsIn(first).isEmpty())
    }

    @Test fun routineStartsWithPlannedSets() = runBlocking {
        val b = bench()
        val routineId = routines.save(
            RoutineDraft(
                name = "Push A",
                exercises = listOf(
                    DraftExercise(
                        key = 1, exercise = b, restSeconds = 120,
                        sets = listOf(DraftSet(2, SetType.WARMUP, 40.0, 10), DraftSet(3, weightKg = 80.0, reps = 5)),
                    )
                ),
            )
        )
        val id = workouts.startFromRoutine(routineId)
        val full = workouts.getFull(id)!!
        assertEquals("Push A", full.workout.name)
        val ex = full.orderedExercises.single()
        assertEquals(120, ex.workoutExercise.restSeconds)
        assertEquals(listOf(SetType.WARMUP, SetType.NORMAL), ex.orderedSets.map { it.type })
        assertEquals(80.0, ex.orderedSets[1].weightKg!!, 1e-9)
        assertFalse(ex.orderedSets.any { it.done })

        // Editing the routine replaces its exercises.
        val draft = routines.loadDraft(routineId)!!
        routines.save(draft.copy(name = "Push B", exercises = draft.exercises.map { it.copy(sets = it.sets.take(1)) }))
        val saved = routines.get(routineId)!!
        assertEquals("Push B", saved.routine.name)
        assertEquals(1, saved.exercises.single().sets.size)
    }

    private suspend fun named(name: String) = exercises.observeAll().first().first { it.name == name }

    private fun ex(key: Long, e: com.ironlog.app.data.db.ExerciseEntity, superset: Int?) =
        DraftExercise(key = key, exercise = e, supersetId = superset, sets = listOf(DraftSet(key * 10, weightKg = 20.0, reps = 10)))

    @Test fun supersetsCarryFromRoutineToWorkoutAndBack() = runBlocking {
        val routineId = routines.save(
            RoutineDraft(
                name = "Arms",
                exercises = listOf(
                    ex(1, named("Bicep Curl (Dumbbell)"), 1),
                    ex(2, named("Triceps Pushdown (Cable)"), 1),
                    ex(3, bench(), null),
                ),
            )
        )
        assertEquals(listOf(1, 1, null), routines.loadDraft(routineId)!!.exercises.map { it.supersetId })

        val workoutId = workouts.startFromRoutine(routineId)
        val full = workouts.getFull(workoutId)!!
        assertEquals(listOf(1, 1, null), full.orderedExercises.map { it.workoutExercise.supersetId })

        full.orderedExercises.forEach { e -> e.orderedSets.forEach { workouts.setDone(it.id, true) } }
        workouts.finish(workoutId)
        val fromWorkout = routines.createFromWorkout(workoutId, "Arms again")!!
        assertEquals(listOf(1, 1, null), routines.loadDraft(fromWorkout)!!.exercises.map { it.supersetId })

        val copy = routines.duplicate(routineId)!!
        assertEquals(listOf(1, 1, null), routines.loadDraft(copy)!!.exercises.map { it.supersetId })
    }

    @Test fun savingADraftNormalizesGroups() = runBlocking {
        val routineId = routines.save(
            RoutineDraft(
                name = "Odd",
                exercises = listOf(ex(1, bench(), 5), ex(2, named("Bicep Curl (Dumbbell)"), null), ex(3, named("Triceps Pushdown (Cable)"), 5)),
            )
        )
        assertEquals(listOf(null, null, null), routines.loadDraft(routineId)!!.exercises.map { it.supersetId })
    }

    private suspend fun groups(workoutId: Long) = workouts.getFull(workoutId)!!.orderedExercises.map { it.workoutExercise.supersetId }
    private suspend fun weIds(workoutId: Long) = workouts.getFull(workoutId)!!.orderedExercises.map { it.workoutExercise.id }

    private suspend fun workoutWith(vararg names: String): Long {
        val id = workouts.startEmpty()
        workouts.addExercises(id, names.map { named(it).id })
        return id
    }

    @Test fun linkAndUnlinkInAWorkout() = runBlocking {
        val id = workoutWith("Bench Press (Barbell)", "Bicep Curl (Dumbbell)", "Triceps Pushdown (Cable)")
        val (a, b, _) = weIds(id)
        workouts.linkSupersetWithNext(id, a)
        assertEquals(listOf(1, 1, null), groups(id))
        workouts.linkSupersetWithNext(id, b)
        assertEquals(listOf(1, 1, 1), groups(id))
        workouts.unlinkSuperset(id, b)
        assertEquals(listOf(null, null, null), groups(id))
    }

    @Test fun movingAwayFromAPartnerDissolvesThePair() = runBlocking {
        val id = workoutWith("Bench Press (Barbell)", "Bicep Curl (Dumbbell)", "Triceps Pushdown (Cable)")
        val (a, b, _) = weIds(id)
        workouts.linkSupersetWithNext(id, a)
        workouts.moveExercise(id, b, 1)
        assertEquals(listOf(null, null, null), groups(id))
    }

    @Test fun removingAPartnerDissolvesThePair() = runBlocking {
        val id = workoutWith("Bench Press (Barbell)", "Bicep Curl (Dumbbell)")
        val (a, _) = weIds(id)
        workouts.linkSupersetWithNext(id, a)
        workouts.removeExercise(id, a)
        assertEquals(listOf(null), groups(id))
    }

    @Test fun finishDropsLonePartner() = runBlocking {
        val id = workoutWith("Bench Press (Barbell)", "Squat (Barbell)")
        val (a, b) = weIds(id)
        workouts.linkSupersetWithNext(id, a)
        workouts.getFull(id)!!.orderedExercises.first().orderedSets.forEach {
            workouts.updateSet(it.copy(weightKg = 60.0, reps = 8, done = true))
        }
        assertEquals(listOf(1, 1), groups(id))
        workouts.finish(id)
        assertEquals(listOf(a), weIds(id))
        assertEquals(listOf(null), groups(id))
        assertFalse(b in weIds(id))
    }

    private suspend fun pushRoutine() = routines.save(RoutineDraft(name = "Push", exercises = listOf(ex(1, bench(), null))))

    @Test fun widgetStartOpensTheRunningWorkout() = runBlocking {
        val routine = pushRoutine()
        val running = workouts.startEmpty()
        assertEquals(running, workouts.workoutFor(LaunchRequest.StartRoutine(routine)))
        assertEquals(running, workouts.workoutFor(LaunchRequest.QuickStart))
        assertEquals(running, workouts.workoutFor(LaunchRequest.OpenRunning))
        assertEquals(running, workouts.getActive()!!.id)
        assertNull(workouts.getFull(running)!!.workout.routineId)
    }

    @Test fun widgetStartStartsTheRoutine() = runBlocking {
        val routine = pushRoutine()
        val id = workouts.workoutFor(LaunchRequest.StartRoutine(routine))!!
        assertEquals(routine, workouts.getFull(id)!!.workout.routineId)
    }

    @Test fun widgetOpenWithNothingRunningDoesNothing() = runBlocking {
        assertNull(workouts.workoutFor(LaunchRequest.OpenRunning))
        assertNull(workouts.getActive())
    }

    @Test fun moveExerciseReorders() = runBlocking {
        val id = workouts.startEmpty()
        val all = exercises.observeAll().first()
        workouts.addExercises(id, listOf(all[0].id, all[1].id, all[2].id))
        val ids = workouts.getFull(id)!!.orderedExercises.map { it.workoutExercise.id }
        workouts.moveExercise(id, ids[2], -1)
        assertEquals(listOf(ids[0], ids[2], ids[1]), workouts.getFull(id)!!.orderedExercises.map { it.workoutExercise.id })
    }

    @Test fun backupRoundTripRestoresEverything() = runBlocking {
        logBench(80.0 to 5, 80.0 to 5)
        routines.createFromWorkout(workouts.observeFinished().first().first().workout.id, "From workout")
        val manager = manager(db)
        val text = manager.encode(manager.createBackup())

        // Wipe and restore into a fresh database.
        val other = IronlogDatabase.inMemory(ApplicationProvider.getApplicationContext())
        val otherManager = manager(other)
        otherManager.restore(otherManager.decode(text), stagedPhotos = null)
        val restored = WorkoutRepository(other).observeFinished().first()
        assertEquals(1, restored.size)
        assertEquals(2, restored.single().exercises.single().sets.size)
        assertEquals("From workout", RoutineRepository(other).observeAll().first().single().routine.name)
        assertEquals(exercises.observeAll().first().size, ExerciseRepository(other).observeAll().first().size)
        other.close()
    }

    @Test fun recentSessionsReturnsNewestFirstAndSkipsActive() = runBlocking {
        val olderAt = now
        logBench(60.0 to 10, 60.0 to 10)
        val newerAt = now
        logBench(80.0 to 8)
        val active = workouts.startEmpty()
        workouts.addExercises(active, listOf(bench().id))

        val sessions = workouts.recentSessions(bench().id, active)

        assertEquals(listOf(newerAt, olderAt), sessions.map { it.startedAt })
        assertEquals(listOf(80.0), sessions[0].sets.map { it.weightKg })
        assertEquals(listOf(60.0, 60.0), sessions[1].sets.map { it.weightKg })
    }

    @Test fun fillTargetOnlyFillsEmptyUndoneWorkingSets() = runBlocking {
        val id = workouts.startEmpty()
        workouts.addExercises(id, listOf(bench().id))
        val weId = workouts.getFull(id)!!.orderedExercises.single().workoutExercise.id
        repeat(3) { workouts.addSet(weId) }
        val (warmup, empty, typed, done) = workouts.getFull(id)!!.orderedExercises.single().orderedSets
        workouts.updateSet(warmup.copy(type = SetType.WARMUP))
        workouts.updateSet(typed.copy(weightKg = 70.0))
        workouts.updateSet(done.copy(done = true))

        workouts.fillTarget(weId, 82.5, 8)

        val after = workouts.getFull(id)!!.orderedExercises.single().orderedSets
        assertEquals(listOf(null, 82.5, 70.0, null), after.map { it.weightKg })
        assertEquals(listOf(null, 8, null, null), after.map { it.reps })
        assertEquals(empty.id, after[1].id)

        // Reps-only: fills reps where reps are empty, leaves weight alone.
        workouts.fillTarget(weId, null, 12)
        val reps = workouts.getFull(id)!!.orderedExercises.single().orderedSets
        assertEquals(listOf(null, 8, 12, null), reps.map { it.reps })
        assertEquals(listOf(null, 82.5, 70.0, null), reps.map { it.weightKg })
    }

    @Test(expected = com.ironlog.app.data.backup.BackupException::class)
    fun garbageIsRejected() {
        manager(db).decode("{\"hello\":1}")
    }

    private fun manager(database: IronlogDatabase): BackupManager {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        return BackupManager(database, PhotoStore(context), context.cacheDir)
    }
}
