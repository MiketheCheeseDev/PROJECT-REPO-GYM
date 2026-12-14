package com.ironlog.app.data.repo

import com.ironlog.app.data.SeedExercises
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.HistorySet
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow

class ExerciseRepository(db: IronlogDatabase) {
    private val dao = db.exerciseDao()

    fun observeAll(): Flow<List<ExerciseEntity>> = dao.observeAll()

    fun observe(id: Long): Flow<ExerciseEntity?> = dao.observe(id)

    fun observeHistory(id: Long): Flow<List<HistorySet>> = dao.observeHistory(id)

    suspend fun get(id: Long): ExerciseEntity? = dao.get(id)

    suspend fun create(
        name: String,
        muscle: MuscleGroup,
        equipment: Equipment,
        type: ExerciseType,
        secondary: List<MuscleGroup> = emptyList(),
    ): Long = dao.insert(
        ExerciseEntity(
            name = name.trim(),
            muscle = muscle,
            equipment = equipment,
            type = type,
            isCustom = true,
            secondaryMuscles = secondary.filter { it != muscle }.distinct(),
        )
    )

    suspend fun update(exercise: ExerciseEntity) = dao.update(exercise.copy(name = exercise.name.trim()))

    suspend fun delete(exercise: ExerciseEntity) = dao.delete(exercise)

    /** Number of workouts (finished or running) that would lose this exercise on delete. */
    suspend fun usageCount(id: Long): Int = dao.usageCount(id)

    /** Inserts the built-in library the first time the app starts. */
    suspend fun ensureSeeded() {
        if (dao.count() == 0) dao.insertAll(SeedExercises.all)
    }

    /**
     * Brings the built-in exercises of an older install up to date, once per seed version, so the
     * owner's own later edits are never overwritten. Version 2 adds secondary muscles.
     */
    suspend fun applySeedUpdates(settings: SettingsRepository) {
        if (settings.seedVersion() < SEED_VERSION) {
            fillSecondaryMuscles()
            settings.setSeedVersion(SEED_VERSION)
        }
    }

    /** Gives built-in exercises without secondary muscles the ones from the library. */
    suspend fun fillSecondaryMuscles() {
        SeedExercises.secondary.forEach { (name, muscles) ->
            dao.fillSecondaryMuscles(name, muscles.joinToString(",") { it.name })
        }
    }

    private companion object {
        const val SEED_VERSION = 2
    }
}
