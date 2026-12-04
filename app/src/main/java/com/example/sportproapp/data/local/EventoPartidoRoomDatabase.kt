package com.example.sportproapp.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [EventoPartidoEntity::class],
    version = 1,
    exportSchema = false
)
abstract class EventoPartidoRoomDatabase : RoomDatabase() {

    abstract fun eventosPartidoDao(): EventoPartidoDao

    companion object {
        private const val DATABASE_NAME = "sportpro_events.db"

        @Volatile
        private var instance: EventoPartidoRoomDatabase? = null

        fun getInstance(context: Context): EventoPartidoRoomDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    EventoPartidoRoomDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
    }
}
