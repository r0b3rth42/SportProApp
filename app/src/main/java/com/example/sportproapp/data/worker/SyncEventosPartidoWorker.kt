package com.example.sportproapp.data.worker

import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import android.content.Context
import com.example.sportproapp.data.local.EventoPartidoRoomDatabase
import com.example.sportproapp.data.model.EventoPartido
import com.example.sportproapp.data.remote.supabase
import io.github.jan.supabase.postgrest.from

class SyncEventosPartidoWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val eventosDao = EventoPartidoRoomDatabase.getInstance(applicationContext).eventosPartidoDao()
        val eventosPendientes = eventosDao.obtenerEventosPendientes()
        var huboErrores = false

        for (eventoLocal in eventosPendientes) {
            val evento = eventoLocal.toRemoteModel()
            val eventoId = evento.id ?: error("El evento local no tiene identificador")
            try {
                supabase.from("eventos_partido").insert(evento)
                eventosDao.marcarSincronizado(eventoId)
            } catch (insertError: Exception) {
                try {
                    val yaExiste = supabase.from("eventos_partido")
                        .select { filter { eq("id", eventoId) } }
                        .decodeList<EventoPartido>()
                        .isNotEmpty()

                    if (yaExiste) {
                        eventosDao.marcarSincronizado(eventoId)
                    } else {
                        Log.e(TAG, "No se pudo sincronizar el evento $eventoId", insertError)
                        huboErrores = true
                    }
                } catch (verificationError: Exception) {
                    Log.e(TAG, "No se pudo verificar el evento $eventoId en Supabase", verificationError)
                    huboErrores = true
                }
            }
        }

        return if (huboErrores) Result.retry() else Result.success()
    }

    companion object {
        private const val TAG = "SyncEventosWorker"
    }
}
