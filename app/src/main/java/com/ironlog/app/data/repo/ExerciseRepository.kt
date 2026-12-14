package com.ironlog.app.data.repo

import com.ironlog.app.data.SeedExercises
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.HistorySet
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.MuscleGroup
import kotlinx.coroutines.flow.Flow

class ExerciseRepository(db: IronlogDatabase) {
    private val dao = db.exerciseDao()

    fun observeAll(): Flow<List<ExerciseEntity>> = dao.observeAll()

    fun observe(id: Long): Flow<ExerciseEntity?> = dao.observe(id)

    fun observeHistory(id: Long): Flow<List<HistorySet>> = dao.observeHistory(id)

    suspend fun get(id: Long): ExerciseEntity? = dao.get(id)

    suspend fun create(name: String, muscle: MuscleGroup, equipment: Equipment, type: ExerciseType): Long =
        dao.insert(
            ExerciseEntity(name = name.trim(), muscle = muscle, equipment = equipment, type = type, isCustom = true)
        )

    suspend fun update(exercise: ExerciseEntity) = dao.update(exercise.copy(name = exercise.name.trim()))

    suspend fun delete(exercise: ExerciseEntity) = dao.delete(exercise)

    /** Number of workouts (finished or running) that would lose this exercise on delete. */
    suspend fun usageCount(id: Long): Int = dao.usageCount(id)

    /** Inserts the built-in library the first time the app starts. */
    suspend fun ensureSeeded() {
        if (dao.count() == 0) dao.insertAll(SeedExercises.all)
    }
}
