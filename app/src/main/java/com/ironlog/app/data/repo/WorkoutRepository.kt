package com.ironlog.app.data.repo

import androidx.room.withTransaction
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.db.WorkoutExerciseEntity
import com.ironlog.app.data.db.WorkoutSetEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.SetType
import com.ironlog.app.domain.RecordKind
import com.ironlog.app.domain.SessionSets
import com.ironlog.app.domain.ExerciseRecords
import com.ironlog.app.domain.computeRecords
import com.ironlog.app.domain.linkWithNext
import com.ironlog.app.domain.newRecords
import com.ironlog.app.domain.normalizeSupersets
import com.ironlog.app.domain.unlinkSuperset as removeFromSuperset
import com.ironlog.app.widget.LaunchRequest
import java.util.Calendar
import kotlinx.coroutines.flow.Flow

data class NewRecord(val exercise: ExerciseEntity, val kind: RecordKind)

class WorkoutRepository(
    private val db: IronlogDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dao = db.workoutDao()
    private val exerciseDao = db.exerciseDao()
    private val routineDao = db.routineDao()

    fun observeActive(): Flow<WorkoutEntity?> = dao.observeActive()

    fun observeFull(id: Long): Flow<WorkoutWithExercises?> = dao.observeFull(id)

    fun observeFinished(): Flow<List<WorkoutWithExercises>> = dao.observeFinished()

    /** Start times of finished workouts, for the week header. */
    fun observeFinishedStarts(): Flow<List<Long>> = dao.observeFinishedStarts()

    fun observeLastRoutineId(): Flow<Long?> = dao.observeLastRoutineId()

    suspend fun getActive(): WorkoutEntity? = dao.getActive()

    suspend fun getFull(id: Long): WorkoutWithExercises? = dao.getFull(id)

    suspend fun countFinishedBefore(time: Long): Int = dao.countFinishedBefore(time)

    suspend fun startEmpty(): Long {
        dao.getActive()?.let { return it.id }
        val now = clock()
        return dao.insertWorkout(WorkoutEntity(name = defaultName(now), startedAt = now))
    }

    /**
     * The workout a widget tap leads to: the running one if there is one (never a second workout),
     * else a new one for a start. Null when there is nothing to show (or the routine is gone).
     */
    suspend fun workoutFor(request: LaunchRequest): Long? {
        dao.getActive()?.let { return it.id }
        return when (request) {
            LaunchRequest.OpenRunning -> null
            LaunchRequest.QuickStart -> startEmpty()
            is LaunchRequest.StartRoutine -> if (routineDao.get(request.id) != null) startFromRoutine(request.id) else null
            // Not about a running workout; the app shows these screens itself.
            is LaunchRequest.OpenWorkout, LaunchRequest.OpenStatistics, is LaunchRequest.OpenMeasurement -> null
        }
    }

    /** Starts a workout pre-filled with the routine's exercises and planned sets. */
    suspend fun startFromRoutine(routineId: Long): Long = db.withTransaction {
        dao.getActive()?.let { return@withTransaction it.id }
        val routine = routineDao.get(routineId)
        val now = clock()
        val workoutId = dao.insertWorkout(
            WorkoutEntity(
                name = routine?.routine?.name ?: defaultName(now),
                notes = routine?.routine?.notes.orEmpty(),
                startedAt = now,
                routineId = routineId,
            )
        )
        routine?.orderedExercises?.forEachIndexed { index, re ->
            val weId = dao.insertExercise(
                WorkoutExerciseEntity(
                    workoutId = workoutId,
                    exerciseId = re.exercise.id,
                    position = index,
                    notes = re.routineExercise.notes,
                    restSeconds = re.routineExercise.restSeconds,
                    supersetId = re.routineExercise.supersetId,
                )
            )
            val planned = re.sets.sortedBy { it.position }
            if (planned.isEmpty()) {
                insertSetsLikeLastTime(weId, re.exercise.id, workoutId)
            } else {
                dao.insertSets(
                    planned.mapIndexed { i, s ->
                        WorkoutSetEntity(
                            workoutExerciseId = weId,
                            position = i,
                            type = s.type,
                            weightKg = s.weightKg,
                            reps = s.reps,
                            durationSec = s.durationSec,
                        )
                    }
                )
            }
        }
        workoutId
    }

    suspend fun addExercises(workoutId: Long, exerciseIds: List<Long>) = db.withTransaction {
        var position = (dao.exercisesOf(workoutId).maxOfOrNull { it.position } ?: -1) + 1
        for (exerciseId in exerciseIds) {
            val weId = dao.insertExercise(
                WorkoutExerciseEntity(workoutId = workoutId, exerciseId = exerciseId, position = position++)
            )
            insertSetsLikeLastTime(weId, exerciseId, workoutId)
        }
    }

    /** Adds as many empty sets as last time (at least one), keeping last time's set types. */
    private suspend fun insertSetsLikeLastTime(workoutExerciseId: Long, exerciseId: Long, workoutId: Long) {
        val previous = exerciseDao.previousSets(exerciseId, workoutId)
        val types = previous.map { it.type }.ifEmpty { listOf(SetType.NORMAL) }.take(MAX_AUTO_SETS)
        dao.insertSets(
            types.mapIndexed { i, type -> WorkoutSetEntity(workoutExerciseId = workoutExerciseId, position = i, type = type) }
        )
    }

    suspend fun previousSets(exerciseId: Long, excludeWorkoutId: Long): List<WorkoutSetEntity> =
        exerciseDao.previousSets(exerciseId, excludeWorkoutId)

    /** The exercise's sets in its last [limit] finished workouts, newest first, for progression targets. */
    suspend fun recentSessions(exerciseId: Long, excludeWorkoutId: Long, limit: Int = 3): List<SessionSets> =
        dao.recentEntries(exerciseId, excludeWorkoutId, limit).map { SessionSets(it.startedAt, dao.setsOf(it.workoutExerciseId)) }

    suspend fun addSet(workoutExerciseId: Long): Long {
        val sets = dao.setsOf(workoutExerciseId)
        val position = (sets.maxOfOrNull { it.position } ?: -1) + 1
        return dao.insertSet(WorkoutSetEntity(workoutExerciseId = workoutExerciseId, position = position))
    }

    suspend fun updateSet(set: WorkoutSetEntity) = dao.updateSet(set)

    /**
     * Writes a target into the exercise's sets that are not done, not warm-ups and still empty: no
     * weight for a weight target, no reps for a reps-only one ([weightKg] null). Typed values stay.
     */
    suspend fun fillTarget(workoutExerciseId: Long, weightKg: Double?, reps: Int) = db.withTransaction {
        val open = dao.setsOf(workoutExerciseId).filter { !it.done && it.type != SetType.WARMUP }
        val filled = if (weightKg != null) {
            open.filter { it.weightKg == null }.map { it.copy(weightKg = weightKg, reps = it.reps ?: reps) }
        } else {
            open.filter { it.reps == null }.map { it.copy(reps = reps) }
        }
        if (filled.isNotEmpty()) dao.updateSets(filled)
    }

    suspend fun setWeight(setId: Long, weightKg: Double?) = dao.setWeight(setId, weightKg)
    suspend fun setReps(setId: Long, reps: Int?) = dao.setReps(setId, reps)
    suspend fun setDuration(setId: Long, seconds: Int?) = dao.setDuration(setId, seconds)
    suspend fun setType(setId: Long, type: SetType) = dao.setType(setId, type)
    suspend fun setDone(setId: Long, done: Boolean) = dao.setDone(setId, done)
    suspend fun setWorkoutName(workoutId: Long, name: String) = dao.setWorkoutName(workoutId, name)
    suspend fun setWorkoutNotes(workoutId: Long, notes: String) = dao.setWorkoutNotes(workoutId, notes)
    suspend fun setExerciseNotes(workoutExerciseId: Long, notes: String) = dao.setExerciseNotes(workoutExerciseId, notes)
    suspend fun setExerciseRest(workoutExerciseId: Long, seconds: Int?) = dao.setExerciseRest(workoutExerciseId, seconds)

    suspend fun deleteSet(setId: Long) = dao.deleteSet(setId)

    suspend fun updateWorkout(workout: WorkoutEntity) = dao.updateWorkout(workout)

    suspend fun updateWorkoutExercise(exercise: WorkoutExerciseEntity) = dao.updateExercise(exercise)

    suspend fun removeExercise(workoutId: Long, workoutExerciseId: Long) = db.withTransaction {
        dao.deleteExercise(workoutExerciseId)
        keepSupersetsValid(workoutId)
    }

    /** Deletes a set and returns what [restore] needs to put it back. */
    suspend fun deleteSetForUndo(setId: Long): Removed? = db.withTransaction {
        val set = dao.getSet(setId) ?: return@withTransaction null
        val workoutId = dao.getExercise(set.workoutExerciseId)?.workoutId ?: return@withTransaction null
        dao.deleteSet(setId)
        Removed(workoutId, exercises = emptyList(), sets = listOf(set))
    }

    /** Removes an exercise with its sets and returns what [restore] needs to put it back, supersets included. */
    suspend fun removeExerciseForUndo(workoutId: Long, workoutExerciseId: Long): Removed? = db.withTransaction {
        val before = dao.exercisesOf(workoutId)
        if (before.none { it.id == workoutExerciseId }) return@withTransaction null
        val sets = dao.setsOf(workoutExerciseId)
        dao.deleteExercise(workoutExerciseId)
        keepSupersetsValid(workoutId)
        Removed(workoutId, exercises = before, sets = sets)
    }

    /** Puts back what a removal took away, with the same ids, order and supersets. Does nothing if the workout is gone. */
    suspend fun restore(removed: Removed) = db.withTransaction {
        if (dao.get(removed.workoutId) == null) return@withTransaction
        val present = dao.exercisesOf(removed.workoutId).associateBy { it.id }
        removed.exercises.filter { it.id !in present }.forEach { dao.insertExercise(it) }
        val back = removed.exercises.filter { it.id in present }.map { old -> present.getValue(old.id).copy(supersetId = old.supersetId) }
        if (back.isNotEmpty()) dao.updateExercises(back)
        val exerciseIds = dao.exercisesOf(removed.workoutId).map { it.id }.toSet()
        val sets = removed.sets.filter { it.workoutExerciseId in exerciseIds && dao.getSet(it.id) == null }
        if (sets.isNotEmpty()) dao.insertSets(sets)
        keepSupersetsValid(removed.workoutId)
    }

    /** Puts an exercise and the next one into one superset (joining their supersets if they have one). */
    suspend fun linkSupersetWithNext(workoutId: Long, workoutExerciseId: Long) =
        changeSupersets(workoutId, workoutExerciseId, ::linkWithNext)

    /** Takes an exercise out of its superset. */
    suspend fun unlinkSuperset(workoutId: Long, workoutExerciseId: Long) =
        changeSupersets(workoutId, workoutExerciseId, ::removeFromSuperset)

    private suspend fun changeSupersets(
        workoutId: Long,
        workoutExerciseId: Long,
        change: (List<Int?>, Int) -> List<Int?>,
    ) = db.withTransaction {
        val list = dao.exercisesOf(workoutId)
        val index = list.indexOfFirst { it.id == workoutExerciseId }
        if (index < 0) return@withTransaction
        writeSupersets(list, change(list.map { it.supersetId }, index))
    }

    /** After the order or the members changed: lone members leave, split groups get their own ids. */
    private suspend fun keepSupersetsValid(workoutId: Long) {
        val list = dao.exercisesOf(workoutId)
        writeSupersets(list, normalizeSupersets(list.map { it.supersetId }))
    }

    private suspend fun writeSupersets(list: List<WorkoutExerciseEntity>, ids: List<Int?>) {
        val changed = list.zip(ids).filter { (e, id) -> e.supersetId != id }.map { (e, id) -> e.copy(supersetId = id) }
        if (changed.isNotEmpty()) dao.updateExercises(changed)
    }

    suspend fun replaceExercise(workoutExerciseId: Long, newExerciseId: Long) {
        val we = dao.getExercise(workoutExerciseId) ?: return
        dao.updateExercise(we.copy(exerciseId = newExerciseId))
    }

    /** Moves an exercise up (delta = -1) or down (delta = +1). */
    suspend fun moveExercise(workoutId: Long, workoutExerciseId: Long, delta: Int) = db.withTransaction {
        val list = dao.exercisesOf(workoutId).toMutableList()
        val from = list.indexOfFirst { it.id == workoutExerciseId }
        val to = from + delta
        if (from < 0 || to !in list.indices) return@withTransaction
        val item = list.removeAt(from)
        list.add(to, item)
        dao.updateExercises(list.mapIndexed { i, e -> e.copy(position = i) })
        keepSupersetsValid(workoutId)
    }

    suspend fun hasCompletedSets(workoutId: Long): Boolean =
        dao.getFull(workoutId)?.exercises?.any { ex -> ex.sets.any { it.done } } == true

    /**
     * Ends the workout: incomplete sets and exercises without sets are removed.
     * Also used to save edits to a finished workout (then the end time is kept).
     */
    suspend fun finish(workoutId: Long) = db.withTransaction {
        dao.deleteUndoneSets(workoutId)
        dao.deleteEmptyExercises(workoutId)
        keepSupersetsValid(workoutId)
        val workout = dao.get(workoutId) ?: return@withTransaction
        if (workout.endedAt == null) dao.updateWorkout(workout.copy(endedAt = clock()))
        Unit
    }

    suspend fun delete(workoutId: Long) = dao.deleteWorkout(workoutId)

    /** An exercise's records from the finished workouts that started before [before]. */
    suspend fun recordsBefore(exerciseId: Long, before: Long): ExerciseRecords =
        computeRecords(exerciseDao.historyBefore(exerciseId, before).map { it.set })

    /** Records this workout beat, compared with all finished workouts that started before it. */
    suspend fun newRecordsIn(workout: WorkoutWithExercises): List<NewRecord> =
        workout.orderedExercises.groupBy { it.exercise.id }.flatMap { (exerciseId, entries) ->
            val exercise = entries.first().exercise
            val before = computeRecords(exerciseDao.historyBefore(exerciseId, workout.workout.startedAt).map { it.set })
            val session = computeRecords(entries.flatMap { it.sets })
            newRecords(exercise.type, before, session).map { NewRecord(exercise, it) }
        }

    private fun defaultName(timeMillis: Long): String {
        val hour = Calendar.getInstance().apply { timeInMillis = timeMillis }.get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..11 -> "Morning workout"
            in 12..16 -> "Afternoon workout"
            in 17..21 -> "Evening workout"
            else -> "Night workout"
        }
    }

    private companion object {
        const val MAX_AUTO_SETS = 10
    }
}

/** Rows a removal took away from a workout, for undo. [exercises] is the whole list as it was, to restore supersets. */
data class Removed(
    val workoutId: Long,
    val exercises: List<WorkoutExerciseEntity>,
    val sets: List<WorkoutSetEntity>,
)
