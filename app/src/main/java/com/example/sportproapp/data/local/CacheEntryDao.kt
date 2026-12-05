package com.example.sportproapp.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface CacheEntryDao {
    @Query("SELECT * FROM cache_entries WHERE cacheKey = :cacheKey")
    suspend fun get(cacheKey: String): CacheEntryEntity?

    @Query("SELECT * FROM cache_entries WHERE instr(cacheKey, :prefix) = 1")
    suspend fun getByPrefix(prefix: String): List<CacheEntryEntity>

    @Query("DELETE FROM cache_entries WHERE instr(cacheKey, :prefix) = 1")
    suspend fun deleteByPrefix(prefix: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: CacheEntryEntity)
}
