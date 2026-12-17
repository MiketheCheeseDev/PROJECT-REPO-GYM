package com.ironlog.app.health

import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import java.time.Instant

/** Health Connect in memory, for tests and the screenshot tour. */
class FakeHealthGateway(
    var status: HealthStatus = HealthStatus.AVAILABLE,
    var allowed: Set<HealthAccess> = HealthAccess.entries.toSet(),
) : HealthGateway {
    val sessions = mutableMapOf<String, SessionOut>()
    val weights = mutableMapOf<String, WeightOut>()
    val weightReadings = mutableListOf<Reading>()
    val bodyFatReadings = mutableListOf<Reading>()
    val readSince = mutableListOf<Instant>()

    /** Name of a call that throws, to test failures; null for none. */
    var failOn: String? = null

    private fun check(call: String) {
        if (failOn == call) throw IllegalStateException("Rate limit reached")
    }

    override fun status() = status

    /** Answers at once with [allowed], as if the owner tapped Allow; no screen opens. */
    override fun permissionContract() = object : ActivityResultContract<Unit, Set<HealthAccess>>() {
        override fun createIntent(context: Context, input: Unit) = Intent()
        override fun parseResult(resultCode: Int, intent: Intent?) = allowed
        override fun getSynchronousResult(context: Context, input: Unit) = SynchronousResult(allowed)
    }

    override suspend fun granted(): Set<HealthAccess> {
        check("granted")
        return allowed
    }

    override suspend fun writeSessions(sessions: List<SessionOut>) {
        check("writeSessions")
        sessions.forEach { s -> if ((this.sessions[s.clientId]?.version ?: Long.MIN_VALUE) < s.version) this.sessions[s.clientId] = s }
    }

    override suspend fun writeWeights(weights: List<WeightOut>) {
        check("writeWeights")
        weights.forEach { w -> if ((this.weights[w.clientId]?.version ?: Long.MIN_VALUE) < w.version) this.weights[w.clientId] = w }
    }

    override suspend fun deleteSessions(clientIds: List<String>) {
        check("deleteSessions")
        clientIds.forEach(sessions::remove)
    }

    override suspend fun deleteWeights(clientIds: List<String>) {
        check("deleteWeights")
        clientIds.forEach(weights::remove)
    }

    override suspend fun readWeights(since: Instant): List<Reading> {
        check("readWeights")
        readSince += since
        return weightReadings.filter { !it.time.isBefore(since) }
    }

    override suspend fun readBodyFat(since: Instant): List<Reading> {
        check("readBodyFat")
        return bodyFatReadings.filter { !it.time.isBefore(since) }
    }
}
