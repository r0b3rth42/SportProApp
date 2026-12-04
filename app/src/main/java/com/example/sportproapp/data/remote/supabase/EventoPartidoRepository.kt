package com.example.sportproapp.data.remote.supabase

import android.content.Context
import android.util.Log
import com.example.sportproapp.data.local.EventoPartidoDao
import com.example.sportproapp.data.local.EventoPartidoEntity
import com.example.sportproapp.data.local.EventoPartidoRoomDatabase
import com.example.sportproapp.data.model.Equipo
import com.example.sportproapp.data.model.EventoPartido
import com.example.sportproapp.data.model.EventoPartidoAuditoria
import com.example.sportproapp.data.model.EventoPartidoUI
import com.example.sportproapp.data.model.TipoEvento
import com.example.sportproapp.data.model.Usuarios
import com.example.sportproapp.data.remote.supabase
import io.github.jan.supabase.postgrest.from
import java.util.UUID

object EventoPartidoRepository {

    private const val TAG = "EventoPartidoRepo"
    private lateinit var applicationContext: Context
    private lateinit var database: EventoPartidoRoomDatabase

    fun initialize(context: Context) {
        applicationContext = context.applicationContext
        database = EventoPartidoRoomDatabase.getInstance(applicationContext)
    }

    private val eventosDao: EventoPartidoDao
        get() {
            check(::database.isInitialized) { "EventoPartidoRepository no ha sido inicializado" }
            return database.eventosPartidoDao()
        }

    suspend fun getEventosPartido(partidoId: Long): Result<List<EventoPartidoUI>> {
        return try {
            val eventosRaw = supabase.from("eventos_partido")
                .select {
                    filter { eq("partido_id", partidoId) }
                }
                .decodeList<EventoPartido>()

            val equipoIds = eventosRaw.map { it.equipoId }.distinct()
            val jugadorIds = (eventosRaw.mapNotNull { it.jugadorId } + eventosRaw.mapNotNull { it.jugadorSaleId }).distinct()

            val equiposMap = if (equipoIds.isNotEmpty()) {
                try {
                    supabase.from("equipos")
                        .select { filter { isIn("id", equipoIds) } }
                        .decodeList<Equipo>()
                        .associateBy { it.id }
                } catch (e: Exception) {
                    Log.w(TAG, "No se pudieron resolver los nombres de equipos del partido $partidoId", e)
                    emptyMap()
                }
            } else emptyMap()

            val usuariosMap = if (jugadorIds.isNotEmpty()) {
                try {
                    supabase.from("usuarios")
                        .select { filter { isIn("id", jugadorIds) } }
                        .decodeList<Usuarios>()
                        .associateBy { it.id }
                } catch (e: Exception) {
                    Log.w(TAG, "No se pudieron resolver los nombres de jugadores del partido $partidoId", e)
                    emptyMap()
                }
            } else emptyMap()

            val listaUI = eventosRaw.sortedByDescending { it.minuto }.map { evt ->
                val equipo = equiposMap[evt.equipoId]
                val usuarioJugador = evt.jugadorId?.let { usuariosMap[it] }
                val usuarioJugadorSale = evt.jugadorSaleId?.let { usuariosMap[it] }

                val nombreJugador = usuarioJugador?.name?.ifBlank { null }
                val nombreJugadorSale = usuarioJugadorSale?.name?.ifBlank { null }

                EventoPartidoUI(
                    id = evt.id ?: "",
                    partidoId = evt.partidoId,
                    equipoId = evt.equipoId,
                    equipoNombre = equipo?.nombre ?: "Equipo",
                    jugadorId = evt.jugadorId,
                    jugadorNombre = nombreJugador,
                    jugadorDorsal = null,
                    tipoEvento = TipoEvento.fromString(evt.tipoEvento),
                    minuto = evt.minuto,
                    detalle = evt.detalle,
                    jugadorSaleId = evt.jugadorSaleId,
                    jugadorSaleNombre = nombreJugadorSale
                )
            }

            try {
                eventosDao.reemplazarEventosRemotos(partidoId, listaUI.map(EventoPartidoEntity::fromRemote))
            } catch (cacheError: Exception) {
                Log.e(TAG, "No se pudo actualizar la caché local de eventos del partido $partidoId", cacheError)
            }

            val eventosPendientes = try {
                eventosDao.obtenerEventosPendientes()
                    .asSequence()
                    .filter { it.partidoId == partidoId }
                    .map(EventoPartidoEntity::toUi)
                    .filterNot { pendiente -> listaUI.any { it.id == pendiente.id } }
                    .toList()
            } catch (cacheError: Exception) {
                Log.e(TAG, "No se pudieron obtener eventos pendientes del partido $partidoId", cacheError)
                emptyList()
            }
            Result.success((listaUI + eventosPendientes).sortedByDescending { it.minuto })
        } catch (e: Exception) {
            Log.e(TAG, "No se pudieron obtener eventos de Supabase para el partido $partidoId", e)
            try {
                val eventosLocales = eventosDao.obtenerEventos(partidoId).map(EventoPartidoEntity::toUi)
                if (eventosLocales.isNotEmpty()) {
                    Result.success(eventosLocales)
                } else {
                    Result.failure(e)
                }
            } catch (localError: Exception) {
                Log.e(TAG, "No se pudieron obtener eventos locales del partido $partidoId", localError)
                Result.failure(localError)
            }
        }
    }

    suspend fun getAuditoriaPartido(partidoId: Long): Result<List<EventoPartidoAuditoria>> {
        return try {
            val auditoria = supabase.from("eventos_partido_auditoria")
                .select {
                    filter { eq("partido_id", partidoId) }
                }
                .decodeList<EventoPartidoAuditoria>()
                .sortedByDescending { it.createdAt }
            Result.success(auditoria)
        } catch (e: Exception) {
            Log.e(TAG, "Error al obtener la auditoría del partido $partidoId", e)
            Result.failure(e)
        }
    }

    suspend fun guardarEvento(
        evento: EventoPartido,
        equipoNombre: String = "Equipo",
        jugadorNombre: String? = null,
        jugadorSaleNombre: String? = null
    ): Result<Unit> {
        return try {
            require(evento.minuto >= 0) { "El minuto no puede ser negativo." }
            val eventoConId = evento.copy(id = evento.id ?: UUID.randomUUID().toString())
            eventosDao.insertarPendiente(
                EventoPartidoEntity.pending(
                    eventoConId,
                    equipoNombre,
                    jugadorNombre,
                    jugadorSaleNombre
                )
            )
            try {
                supabase.from("eventos_partido").insert(eventoConId)
                eventosDao.marcarSincronizado(requireNotNull(eventoConId.id))
            } catch (syncError: Exception) {
                Log.w(TAG, "El evento se guardó localmente y se sincronizará en segundo plano", syncError)
                try {
                    EventoPartidoSync.programar(applicationContext)
                } catch (scheduleError: Exception) {
                    Log.e(TAG, "No se pudo programar la sincronización del evento", scheduleError)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al guardar evento de partido localmente", e)
            Result.failure(e)
        }
    }

    suspend fun eliminarEvento(eventoId: String): Result<Unit> {
        return try {
            val pendiente = eventosDao.estaPendiente(eventoId)
            if (pendiente) {
                eventosDao.eliminarEvento(eventoId)
                return Result.success(Unit)
            }
            supabase.from("eventos_partido").delete {
                filter { eq("id", eventoId) }
            }
            eventosDao.eliminarEvento(eventoId)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al eliminar evento $eventoId", e)
            Result.failure(e)
        }
    }

    suspend fun actualizarEvento(eventoId: String, minuto: Int, detalle: String?): Result<Unit> {
        return try {
            require(minuto >= 0) { "El minuto no puede ser negativo." }
            supabase.from("eventos_partido").update({
                set("minuto", minuto)
                set("detalle", detalle)
            }) {
                filter { eq("id", eventoId) }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al actualizar evento $eventoId", e)
            Result.failure(e)
        }
    }
}
