package com.ironlog.app.health

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Health Connect sync on this phone. [written] maps each record Ironlog put into Health Connect
 * (by client id) to what it was written from, so a later sync can send what is new or changed and
 * remove what was deleted here.
 */
data class HealthState(
    val enabled: Boolean = false,
    val lastSyncAt: Long? = null,
    val lastReadAt: Long? = null,
    val lastError: String? = null,
    val written: Map<String, String> = emptyMap(),
    /** When sync was first switched on, which is when Health Connect first gave access. */
    val firstOnAt: Long? = null,
)

/** Kept out of Android's backups (see the backup rules): it describes this phone's Health Connect. */
private val Context.healthDataStore by preferencesDataStore(name = "health")

class HealthStore(private val store: DataStore<Preferences>) {
    private object Keys {
        val enabled = booleanPreferencesKey("enabled")
        val lastSync = longPreferencesKey("last_sync")
        val lastRead = longPreferencesKey("last_read")
        val lastError = stringPreferencesKey("last_error")
        val written = stringSetPreferencesKey("written")
        val firstOn = longPreferencesKey("first_on")
    }

    val state: Flow<HealthState> = store.data.map { p ->
        HealthState(
            enabled = p[Keys.enabled] ?: false,
            lastSyncAt = p[Keys.lastSync],
            lastReadAt = p[Keys.lastRead],
            lastError = p[Keys.lastError],
            written = p[Keys.written].orEmpty().associate { it.substringBefore(SEPARATOR) to it.substringAfter(SEPARATOR, "") },
            firstOnAt = p[Keys.firstOn],
        )
    }

    suspend fun current(): HealthState = state.first()

    /** Switches sync on or off. The first switch on [at] is kept for good. */
    suspend fun setEnabled(value: Boolean, at: Long? = null) = store.edit {
        it[Keys.enabled] = value
        if (value && at != null && it[Keys.firstOn] == null) it[Keys.firstOn] = at
    }

    /** A sync went through. [readAt] is set when readings were read. */
    suspend fun recordSuccess(at: Long, readAt: Long?) = store.edit {
        it[Keys.lastSync] = at
        if (readAt != null) it[Keys.lastRead] = readAt
        it.remove(Keys.lastError)
    }

    suspend fun recordError(message: String) = store.edit { it[Keys.lastError] = message }

    suspend fun setWritten(written: Map<String, String>) = store.edit {
        it[Keys.written] = written.map { (id, key) -> "$id$SEPARATOR$key" }.toSet()
    }

    companion object {
        private const val SEPARATOR = '|'

        fun create(context: Context) = HealthStore(context.applicationContext.healthDataStore)
    }
}
