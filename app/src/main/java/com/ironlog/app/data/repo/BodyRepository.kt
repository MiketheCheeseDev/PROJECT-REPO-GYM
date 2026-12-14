package com.ironlog.app.data.repo

import androidx.room.withTransaction
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.db.ProgressPhotoEntity
import com.ironlog.app.data.photos.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.InputStream

/** Measurements the user defines and progress photos. */
class BodyRepository(private val db: IronlogDatabase, val photos: PhotoStore) {
    private val dao = db.bodyDao()

    // ---- Measurements ----

    fun observeTypes(): Flow<List<MeasurementTypeEntity>> = dao.observeTypes()

    fun observeType(id: Long): Flow<MeasurementTypeEntity?> = dao.observeType(id)

    fun observeMeasurements(): Flow<List<MeasurementEntity>> = dao.observeMeasurements()

    fun observeMeasurements(typeId: Long): Flow<List<MeasurementEntity>> = dao.observeMeasurements(typeId)

    /** Adds types at the end of the list, in the given order. Pairs are name to unit. */
    suspend fun addTypes(types: List<Pair<String, String>>) = db.withTransaction {
        var position = dao.maxTypePosition()
        types.forEach { (name, unit) ->
            dao.insertType(MeasurementTypeEntity(name = name.trim(), unit = unit.trim(), position = ++position))
        }
    }

    suspend fun updateType(type: MeasurementTypeEntity) =
        dao.updateTypes(listOf(type.copy(name = type.name.trim(), unit = type.unit.trim())))

    /** Deletes the type and every value logged for it. */
    suspend fun deleteType(id: Long) = dao.deleteType(id)

    /** Moves a type one place up ([delta] = -1) or down (+1). */
    suspend fun moveType(id: Long, delta: Int) = db.withTransaction {
        val list = dao.types().toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to !in list.indices) return@withTransaction
        list.add(to, list.removeAt(from))
        dao.updateTypes(list.mapIndexed { i, t -> t.copy(position = i) })
    }

    /** Saves one value per type, all at [takenAt]. */
    suspend fun log(values: Map<Long, Double>, takenAt: Long) =
        dao.insertMeasurements(values.map { (typeId, value) -> MeasurementEntity(typeId = typeId, value = value, takenAt = takenAt) })

    suspend fun updateMeasurement(row: MeasurementEntity) = dao.updateMeasurement(row)

    suspend fun deleteMeasurement(id: Long) = dao.deleteMeasurement(id)

    // ---- Progress photos ----

    fun observePhotos(): Flow<List<ProgressPhotoEntity>> = dao.observePhotos()

    fun observePhoto(id: Long): Flow<ProgressPhotoEntity?> = dao.observePhoto(id)

    /** Stores the image and adds it with its own date if it has one, else [fallbackTakenAt]. */
    suspend fun addPhoto(open: () -> InputStream?, fallbackTakenAt: Long = System.currentTimeMillis()): Long {
        val imported = withContext(Dispatchers.IO) { photos.import(open) }
        return dao.insertPhoto(ProgressPhotoEntity(fileName = imported.fileName, takenAt = imported.takenAt ?: fallbackTakenAt))
    }

    suspend fun updatePhoto(photo: ProgressPhotoEntity) = dao.updatePhoto(photo.copy(note = photo.note.trim()))

    suspend fun deletePhoto(photo: ProgressPhotoEntity) {
        dao.deletePhoto(photo.id)
        withContext(Dispatchers.IO) { photos.delete(photo.fileName) }
    }
}
