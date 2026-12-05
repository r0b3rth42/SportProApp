package com.example.sportproapp.data.local

import android.content.Context
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object LocalCacheStore {
    private const val TAG = "LocalCacheStore"
    private val mutexes = ConcurrentHashMap<String, Mutex>()
    private lateinit var database: AppCacheDatabase

    fun initialize(context: Context) {
        database = AppCacheDatabase.getInstance(context.applicationContext)
    }

    private val dao: CacheEntryDao
        get() {
            check(::database.isInitialized) { "LocalCacheStore no ha sido inicializado" }
            return database.cacheEntryDao()
        }

    suspend fun get(cacheKey: String): String? = mutexFor(cacheKey).withLock {
        dao.get(cacheKey)?.payload
    }

    suspend fun put(cacheKey: String, payload: String) {
        mutexFor(cacheKey).withLock {
            dao.put(CacheEntryEntity(cacheKey, payload))
        }
    }

    suspend fun getByPrefix(prefix: String): List<CacheEntryEntity> = dao.getByPrefix(prefix)

    suspend fun removeByPrefix(prefix: String) {
        dao.deleteByPrefix(prefix)
    }

    suspend fun <T> getOrFetch(
        cacheKey: String,
        decode: (String) -> T,
        encode: (T) -> String,
        fetch: suspend () -> T
    ): T = mutexFor(cacheKey).withLock {
        val cached = try {
            dao.get(cacheKey)?.payload?.let(decode)
        } catch (cacheError: Exception) {
            Log.e(TAG, "No se pudo leer la entrada local '$cacheKey'; se volverá a cargar", cacheError)
            null
        }
        if (cached != null) return@withLock cached

        val value = fetch()
        try {
            dao.put(CacheEntryEntity(cacheKey, encode(value)))
        } catch (cacheError: Exception) {
            Log.e(TAG, "No se pudo guardar la entrada local '$cacheKey'", cacheError)
        }
        value
    }

    suspend fun updateIfPresent(cacheKey: String, transform: (String) -> String) {
        mutexFor(cacheKey).withLock {
            val existing = dao.get(cacheKey) ?: return@withLock
            dao.put(existing.copy(payload = transform(existing.payload)))
        }
    }

    suspend fun updateByPrefix(prefix: String, transform: (String) -> String) {
        val keys = dao.getByPrefix(prefix).map { it.cacheKey }
        keys.forEach { key -> updateIfPresent(key, transform) }
    }

    private fun mutexFor(cacheKey: String): Mutex =
        mutexes.getOrPut(cacheKey) { Mutex() }
}
