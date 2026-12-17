package com.ironlog.app.data.repo

import androidx.room.withTransaction
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.RoutineEntity
import com.ironlog.app.data.db.RoutineExerciseEntity
import com.ironlog.app.data.db.RoutineSetEntity
import com.ironlog.app.data.db.RoutineWithExercises
import com.ironlog.app.data.model.DraftExercise
import com.ironlog.app.data.model.DraftSet
import com.ironlog.app.data.model.RoutineDraft
import com.ironlog.app.domain.normalizeSupersets
import kotlinx.coroutines.flow.Flow

class RoutineRepository(private val db: IronlogDatabase) {
    private val dao = db.routineDao()
    private val workoutDao = db.workoutDao()

    fun observeAll(): Flow<List<RoutineWithExercises>> = dao.observeAll()

    suspend fun get(id: Long): RoutineWithExercises? = dao.get(id)

    suspend fun loadDraft(id: Long): RoutineDraft? {
        val routine = dao.get(id) ?: return null
        var key = 0L
        return RoutineDraft(
            id = routine.routine.id,
            name = routine.routine.name,
            notes = routine.routine.notes,
            exercises = routine.orderedExercises.map { re ->
                DraftExercise(
                    key = key++,
                    exercise = re.exercise,
                    notes = re.routineExercise.notes,
                    restSeconds = re.routineExercise.restSeconds,
                    supersetId = re.routineExercise.supersetId,
                    sets = re.sets.sortedBy { it.position }.map {
                        DraftSet(key++, it.type, it.weightKg, it.reps, it.durationSec)
                    },
                )
            },
        )
    }

    /** Creates or replaces a routine with the content of [draft]. Returns its id. */
    suspend fun save(draft: RoutineDraft): Long = db.withTransaction {
        val name = draft.name.trim().ifEmpty { "Routine" }
        val routineId = if (draft.id == null) {
            dao.insertRoutine(RoutineEntity(name = name, notes = draft.notes, position = dao.nextPosition()))
        } else {
            val existing = dao.get(draft.id)?.routine
                ?: RoutineEntity(id = draft.id, name = name, position = dao.nextPosition())
            dao.updateRoutine(existing.copy(name = name, notes = draft.notes))
            dao.clearExercises(draft.id)
            draft.id
        }
        val supersets = normalizeSupersets(draft.exercises.map { it.supersetId })
        draft.exercises.forEachIndexed { index, ex ->
            val reId = dao.insertExercise(
                RoutineExerciseEntity(
                    routineId = routineId,
                    exerciseId = ex.exercise.id,
                    position = index,
                    notes = ex.notes,
                    restSeconds = ex.restSeconds,
                    supersetId = supersets[index],
                )
            )
            dao.insertSets(
                ex.sets.mapIndexed { i, s ->
                    RoutineSetEntity(
                        routineExerciseId = reId,
                        position = i,
                        type = s.type,
                        weightKg = s.weightKg,
                        reps = s.reps,
                        durationSec = s.durationSec,
                    )
                }
            )
        }
        routineId
    }

    suspend fun delete(id: Long) = dao.deleteRoutine(id)

    suspend fun duplicate(id: Long): Long? {
        val draft = loadDraft(id) ?: return null
        return save(draft.copy(id = null, name = "${draft.name} (copy)"))
    }

    /** Saves the exercises and completed sets of a workout as a new routine. */
    suspend fun createFromWorkout(workoutId: Long, name: String): Long? {
        val workout = workoutDao.getFull(workoutId) ?: return null
        var key = 0L
        val draft = RoutineDraft(
            name = name,
            exercises = workout.orderedExercises.map { we ->
                DraftExercise(
                    key = key++,
                    exercise = we.exercise,
                    notes = we.workoutExercise.notes,
                    restSeconds = we.workoutExercise.restSeconds,
                    supersetId = we.workoutExercise.supersetId,
                    sets = we.orderedSets.filter { it.done }.map {
                        DraftSet(key++, it.type, it.weightKg, it.reps, it.durationSec)
                    },
                )
            },
        )
        return save(draft)
    }
}
