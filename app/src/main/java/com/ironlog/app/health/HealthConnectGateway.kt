package com.ironlog.app.health

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Mass
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.reflect.KClass

/** Health Connect on this phone. The client is made on first use, so a phone without it never loads it. */
class HealthConnectGateway(context: Context) : HealthGateway {
    private val context = context.applicationContext
    private val client by lazy { HealthConnectClient.getOrCreate(this.context) }

    private val permissionFor = mapOf(
        HealthAccess.WRITE_EXERCISE to HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthAccess.WRITE_WEIGHT to HealthPermission.getWritePermission(WeightRecord::class),
        HealthAccess.READ_WEIGHT to HealthPermission.getReadPermission(WeightRecord::class),
        HealthAccess.READ_BODY_FAT to HealthPermission.getReadPermission(BodyFatRecord::class),
    )

    private fun Set<String>.toAccess(): Set<HealthAccess> = permissionFor.filterValues { it in this }.keys

    override fun status(): HealthStatus = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.P -> HealthStatus.NOT_SUPPORTED
        else -> when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthStatus.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthStatus.NEEDS_UPDATE
            else -> HealthStatus.NOT_INSTALLED
        }
    }

    override suspend fun granted(): Set<HealthAccess> = client.permissionController.getGrantedPermissions().toAccess()

    override fun permissionContract() = object : ActivityResultContract<Unit, Set<HealthAccess>>() {
        private val inner = PermissionController.createRequestPermissionResultContract()
        private val all get() = permissionFor.values.toSet()

        override fun createIntent(context: Context, input: Unit): Intent = inner.createIntent(context, all)

        override fun parseResult(resultCode: Int, intent: Intent?) = inner.parseResult(resultCode, intent).toAccess()

        override fun getSynchronousResult(context: Context, input: Unit) =
            inner.getSynchronousResult(context, all)?.let { SynchronousResult(it.value.toAccess()) }
    }

    override suspend fun writeSessions(sessions: List<SessionOut>) {
        if (sessions.isEmpty()) return
        client.insertRecords(
            sessions.map { s ->
                ExerciseSessionRecord(
                    startTime = s.start,
                    startZoneOffset = offset(s.start),
                    endTime = s.end,
                    endZoneOffset = offset(s.end),
                    metadata = Metadata.manualEntry(clientRecordId = s.clientId, clientRecordVersion = s.version),
                    exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
                    title = s.title,
                    notes = s.notes.ifBlank { null },
                )
            }
        )
    }

    override suspend fun writeWeights(weights: List<WeightOut>) {
        if (weights.isEmpty()) return
        client.insertRecords(
            weights.map { w ->
                WeightRecord(
                    time = w.time,
                    zoneOffset = offset(w.time),
                    weight = Mass.kilograms(w.kg),
                    metadata = Metadata.manualEntry(clientRecordId = w.clientId, clientRecordVersion = w.version),
                )
            }
        )
    }

    override suspend fun deleteSessions(clientIds: List<String>) {
        if (clientIds.isNotEmpty()) client.deleteRecords(ExerciseSessionRecord::class, emptyList(), clientIds)
    }

    override suspend fun deleteWeights(clientIds: List<String>) {
        if (clientIds.isNotEmpty()) client.deleteRecords(WeightRecord::class, emptyList(), clientIds)
    }

    override suspend fun readWeights(since: Instant): List<Reading> =
        readAll(WeightRecord::class, since).map { Reading(it.time, it.weight.inKilograms, isOwn(it.metadata)) }

    override suspend fun readBodyFat(since: Instant): List<Reading> =
        readAll(BodyFatRecord::class, since).map { Reading(it.time, it.percentage.value, isOwn(it.metadata)) }

    private fun isOwn(metadata: Metadata) = metadata.dataOrigin.packageName == context.packageName

    private suspend fun <T : Record> readAll(type: KClass<T>, since: Instant): List<T> {
        val records = mutableListOf<T>()
        var token: String? = null
        do {
            val response = client.readRecords(
                ReadRecordsRequest(type, TimeRangeFilter.after(since), pageSize = PAGE_SIZE, pageToken = token)
            )
            records += response.records
            token = response.pageToken
        } while (token != null)
        return records
    }

    private fun offset(at: Instant): ZoneOffset = ZoneId.systemDefault().rules.getOffset(at)

    private companion object {
        const val PAGE_SIZE = 1_000
    }
}
