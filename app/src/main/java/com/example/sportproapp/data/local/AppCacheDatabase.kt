package com.example.sportproapp.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CacheEntryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppCacheDatabase : RoomDatabase() {
    abstract fun cacheEntryDao(): CacheEntryDao

    companion object {
        @Volatile
        private var instance: AppCacheDatabase? = null

        fun getInstance(context: Context): AppCacheDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppCacheDatabase::class.java,
                    "sportpro_cache.db"
                ).build().also { instance = it }
            }
    }
}
