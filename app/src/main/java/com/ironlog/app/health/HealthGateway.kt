package com.ironlog.app.health

import androidx.activity.result.contract.ActivityResultContract
import java.time.Instant

/** Whether Health Connect can be used on this phone. */
enum class HealthStatus { AVAILABLE, NOT_INSTALLED, NEEDS_UPDATE, NOT_SUPPORTED }

/** What the owner can allow Ironlog to do in Health Connect. */
enum class HealthAccess { WRITE_EXERCISE, WRITE_WEIGHT, READ_WEIGHT, READ_BODY_FAT }

/** A finished workout as a strength training session. */
data class SessionOut(
    val clientId: String,
    val start: Instant,
    val end: Instant,
    val title: String,
    val notes: String,
    val version: Long,
)

/** A body weight typed in Ironlog. */
data class WeightOut(val clientId: String, val time: Instant, val kg: Double, val version: Long)

/** A reading from Health Connect: kg for weight, percent for body fat. */
data class Reading(val time: Instant, val value: Double, val fromThisApp: Boolean)

/**
 * Everything Ironlog asks of Health Connect. Writes with a client id that already exists replace
 * the record when the version is higher. Calls can throw (no permission, quota, Health Connect
 * gone); the caller records the error.
 */
interface HealthGateway {
    fun status(): HealthStatus
    suspend fun granted(): Set<HealthAccess>

    /** Asks the owner for every [HealthAccess] on Health Connect's own screen; gives back what is allowed. */
    fun permissionContract(): ActivityResultContract<Unit, Set<HealthAccess>>

    suspend fun writeSessions(sessions: List<SessionOut>)
    suspend fun writeWeights(weights: List<WeightOut>)
    suspend fun deleteSessions(clientIds: List<String>)
    suspend fun deleteWeights(clientIds: List<String>)
    suspend fun readWeights(since: Instant): List<Reading>
    suspend fun readBodyFat(since: Instant): List<Reading>
}
