package com.ironlog.app.data.coach

/** Keeps the key in memory, for tests. */
class MemoryKeyStore(var key: String? = null) : ApiKeyStore {
    override fun read(): String? = key
    override fun write(key: String?) {
        this.key = key
    }
}
