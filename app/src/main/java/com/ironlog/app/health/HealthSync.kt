package com.ironlog.app.health

import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.repo.GoalRepository
import com.ironlog.app.data.settings.SettingsRepository
import com.ironlog.app.domain.bodyWeightUnit
import com.ironlog.app.domain.kgToUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import kotlin.math.roundToLong

/** What one sync did, for the "Sync now" message. */
data class SyncOutcome(
    val sentWorkouts: Int = 0,
    val sentWeights: Int = 0,
    val removed: Int = 0,
    val imported: Int = 0,
    val error: String? = null,
)

/**
 * Keeps Health Connect in step with Ironlog while the app runs: finished workouts and typed body
 * weights go there, weight and body fat from other apps come back. Each part runs only with its
 * permission. What was written is remembered by client id, so deletions here (one entry, a whole
 * measurement, a restored backup) are removed there at the next sync.
 */
class HealthSync(
    val gateway: HealthGateway,
    private val store: HealthStore,
    private val db: IronlogDatabase,
    private val settings: SettingsRepository,
    private val goals: GoalRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val workoutDao get() = db.workoutDao()
    private val bodyDao get() = db.bodyDao()

    val state: Flow<HealthState> = store.state

    suspend fun setEnabled(value: Boolean) = store.setEnabled(value, at = clock())

    /** On app open: syncs when switched on and the last sync is older than 15 minutes. */
    suspend fun syncIfDue() {
        val s = store.current()
        if (s.enabled && (s.lastSyncAt == null || clock() - s.lastSyncAt >= DUE_AFTER_MS)) sync()
    }

    /** Syncs after workouts are finished or deleted and measurements change, while switched on. */
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope, debounceMs: Long = 2_000) {
        val workouts = workoutDao.observeFinishedIds().distinctUntilChanged().drop(1).map { }
        val measurements = bodyDao.observeMeasurements().distinctUntilChanged().drop(1).map { }
        scope.launch {
            merge(workouts, measurements).debounce(debounceMs).collect {
                if (store.current().enabled) sync()
            }
        }
    }

    /** One sync, never two at once. Does nothing while switched off. Errors are recorded, not thrown. */
    suspend fun sync(): SyncOutcome = mutex.withLock {
        val state = store.current()
        if (!state.enabled) return@withLock SyncOutcome()
        val written = state.written.toMutableMap()
        var out = SyncOutcome()
        try {
            check(gateway.status() == HealthStatus.AVAILABLE) { "Health Connect is not available" }
            val now = clock()
            val granted = gateway.granted()
            val unit = settings.current().unit
            if (HealthAccess.WRITE_EXERCISE in granted) out = sendWorkouts(written, unit, out)
            if (HealthAccess.WRITE_WEIGHT in granted) out = sendWeights(written, now, out)
            val reads = HealthAccess.READ_WEIGHT in granted || HealthAccess.READ_BODY_FAT in granted
            if (reads) out = importReadings(granted, state, now, unit, out)
            store.setWritten(written)
            store.recordSuccess(now, readAt = if (reads) now else null)
            out
        } catch (e: CancellationException) {
            store.setWritten(written)
            throw e
        } catch (e: Exception) {
            store.setWritten(written)
            val message = e.message ?: e.javaClass.simpleName
            store.recordError(message)
            out.copy(error = message)
        }
    }

    private suspend fun sendWorkouts(written: MutableMap<String, String>, unit: WeightUnit, out: SyncOutcome): SyncOutcome {
        val finished = workoutDao.finishedIds().map(::workoutClientId).toSet()
        val gone = written.keys.filter { it.startsWith(WORKOUT_PREFIX) && it !in finished }
        gone.chunked(CHUNK).forEach { ids ->
            gateway.deleteSessions(ids)
            ids.forEach(written::remove)
        }
        var sent = 0
        val ids = workoutDao.finishedIds().filter { workoutClientId(it) !in written }.sorted()
        ids.chunked(CHUNK).forEach { chunk ->
            val sessions = chunk.mapNotNull { workoutDao.getFull(it) }.filter { it.workout.endedAt != null }.map { sessionFor(it, unit) }
            gateway.writeSessions(sessions)
            sessions.forEach { written[it.clientId] = it.version.toString() }
            sent += sessions.size
        }
        return out.copy(sentWorkouts = out.sentWorkouts + sent, removed = out.removed + gone.size)
    }

    private suspend fun sendWeights(written: MutableMap<String, String>, now: Long, out: SyncOutcome): SyncOutcome {
        val type = bodyDao.types().firstOrNull { bodyWeightUnit(it) != null }
        val unit = type?.let(::bodyWeightUnit)
        val entries = type?.let { bodyDao.observeMeasurements(it.id).first() }.orEmpty().filter { !it.fromHealth }
        val current = entries.associateBy { weightClientId(it.id) }
        val gone = written.keys.filter { it.startsWith(WEIGHT_PREFIX) && it !in current }
        gone.chunked(CHUNK).forEach { ids ->
            gateway.deleteWeights(ids)
            ids.forEach(written::remove)
        }
        val changed = entries.filter { written[weightClientId(it.id)] != weightKey(it) }
        if (unit != null) {
            changed.chunked(CHUNK).forEach { chunk ->
                gateway.writeWeights(chunk.map { weightFor(it, unit, version = now) })
                chunk.forEach { written[weightClientId(it.id)] = weightKey(it) }
            }
        }
        return out.copy(sentWeights = out.sentWeights + changed.size, removed = out.removed + gone.size)
    }

    private suspend fun importReadings(
        granted: Set<HealthAccess>,
        state: HealthState,
        now: Long,
        unit: WeightUnit,
        out: SyncOutcome,
    ): SyncOutcome {
        // Health Connect reads other apps' data only from 30 days before Ironlog was first given
        // access; asking for older is an error. A day less keeps clear of that edge.
        val earliest = (state.firstOnAt ?: now) - READ_WINDOW_MS
        val since = Instant.ofEpochMilli(((state.lastReadAt ?: earliest) - OVERLAP_MS).coerceAtLeast(earliest))
        var imported = 0
        if (HealthAccess.READ_WEIGHT in granted) {
            val readings = gateway.readWeights(since).filter { !it.fromThisApp }
            if (readings.isNotEmpty()) {
                val type = bodyDao.types().firstOrNull { bodyWeightUnit(it) != null } ?: addType(BODY_WEIGHT, unit.label)
                val typeUnit = bodyWeightUnit(type) ?: unit
                imported += insertNew(type.id, readings) { kgToUnit(it, typeUnit) }
            }
        }
        if (HealthAccess.READ_BODY_FAT in granted) {
            val readings = gateway.readBodyFat(since).filter { !it.fromThisApp }
            if (readings.isNotEmpty()) {
                val type = bodyDao.types().firstOrNull { it.name.trim().equals(BODY_FAT, ignoreCase = true) } ?: addType(BODY_FAT, "%")
                imported += insertNew(type.id, readings) { it }
            }
        }
        if (imported > 0) goals.checkAchievements()
        return out.copy(imported = out.imported + imported)
    }

    /** Adds readings whose time no entry of the type has yet. Returns how many. */
    private suspend fun insertNew(typeId: Long, readings: List<Reading>, convert: (Double) -> Double): Int {
        val taken = bodyDao.observeMeasurements(typeId).first().map { it.takenAt }.toSet()
        val rows = readings
            .distinctBy { it.time.toEpochMilli() }
            .filter { it.time.toEpochMilli() !in taken }
            .map { MeasurementEntity(typeId = typeId, value = round2(convert(it.value)), takenAt = it.time.toEpochMilli(), fromHealth = true) }
        if (rows.isNotEmpty()) bodyDao.insertMeasurements(rows)
        return rows.size
    }

    private suspend fun addType(name: String, unit: String): MeasurementTypeEntity {
        val type = MeasurementTypeEntity(name = name, unit = unit, position = bodyDao.maxTypePosition() + 1)
        return type.copy(id = bodyDao.insertType(type))
    }

    private fun round2(value: Double) = (value * 100).roundToLong() / 100.0

    private companion object {
        const val DUE_AFTER_MS = 15 * 60_000L
        const val OVERLAP_MS = 2 * 86_400_000L
        const val READ_WINDOW_MS = 29 * 86_400_000L
        const val CHUNK = 200
        const val WORKOUT_PREFIX = "workout-"
        const val WEIGHT_PREFIX = "weight-"
        const val BODY_WEIGHT = "Body weight"
        const val BODY_FAT = "Body fat"
    }
}
