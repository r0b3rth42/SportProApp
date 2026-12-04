package com.example.sportproapp.data.remote.supabase

import android.util.Log
import com.example.sportproapp.data.remote.supabase
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import java.util.UUID

object PartidoRealtimeRepository {
    private const val TAG = "PartidoRealtimeRepo"

    @OptIn(FlowPreview::class)
    suspend fun escucharCambios(partidoId: Long, alCambiar: suspend () -> Unit) {
        val canal = supabase.channel("partido-$partidoId-${UUID.randomUUID()}")
        try {
            val cambiosPartido = canal.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                table = "partido"
                filter("id", FilterOperator.EQ, partidoId)
            }
            val cambiosMarcador = canal.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                table = "partido_equipo"
                filter("partido_id", FilterOperator.EQ, partidoId)
            }
            val eventosNuevos = canal.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = "eventos_partido"
                filter("partido_id", FilterOperator.EQ, partidoId)
            }
            val eventosEditados = canal.postgresChangeFlow<PostgresAction.Update>(schema = "public") {
                table = "eventos_partido"
                filter("partido_id", FilterOperator.EQ, partidoId)
            }
            val eventosEliminados = canal.postgresChangeFlow<PostgresAction.Delete>(schema = "public") {
                table = "eventos_partido"
                filter("partido_id", FilterOperator.EQ, partidoId)
            }
            val cambios: Flow<PostgresAction> = merge(
                cambiosPartido,
                cambiosMarcador,
                eventosNuevos,
                eventosEditados,
                eventosEliminados
            )

            canal.subscribe()
            cambios.debounce(150L).collect { alCambiar() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error al escuchar cambios del partido $partidoId", e)
        } finally {
            withContext(NonCancellable) { supabase.realtime.removeChannel(canal) }
        }
    }
}
