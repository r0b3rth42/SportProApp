package com.example.sportproapp

import android.app.Application
import android.util.Log
import com.example.sportproapp.data.local.LocalCacheStore
import com.example.sportproapp.data.remote.supabase.EventoPartidoRepository
import com.example.sportproapp.data.remote.supabase.EventoPartidoSync

class SportProApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            LocalCacheStore.initialize(this)
        } catch (error: Exception) {
            Log.e(TAG, "No se pudo inicializar la caché local", error)
        }
        try {
            EventoPartidoRepository.initialize(this)
            EventoPartidoSync.programar(this)
        } catch (error: Exception) {
            Log.e(TAG, "No se pudo programar la sincronización de eventos", error)
        }
    }

    companion object {
        private const val TAG = "SportProApplication"
    }
}
