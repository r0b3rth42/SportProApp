package com.example.sportproapp.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
abstract class EventoPartidoDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertarPendiente(evento: EventoPartidoEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertarEventoRemotoSiNoExiste(evento: EventoPartidoEntity)

    @Query(
        """
        UPDATE eventos_partido SET
            partido_id = :partidoId,
            equipo_id = :equipoId,
            equipo_nombre = :equipoNombre,
            jugador_id = :jugadorId,
            jugador_nombre = :jugadorNombre,
            tipo_evento = :tipoEvento,
            minuto = :minuto,
            detalle = :detalle,
            jugador_sale_id = :jugadorSaleId,
            jugador_sale_nombre = :jugadorSaleNombre
        WHERE id = :id AND pendiente_sincronizacion = 0
        """
    )
    abstract suspend fun actualizarEventoRemoto(
        id: String,
        partidoId: Long,
        equipoId: String,
        equipoNombre: String,
        jugadorId: String?,
        jugadorNombre: String?,
        tipoEvento: String,
        minuto: Int,
        detalle: String?,
        jugadorSaleId: String?,
        jugadorSaleNombre: String?
    )

    @Query(
        "DELETE FROM eventos_partido WHERE partido_id = :partidoId AND pendiente_sincronizacion = 0"
    )
    abstract suspend fun eliminarEventosRemotosSincronizados(partidoId: Long)

    @Transaction
    open suspend fun reemplazarEventosRemotos(
        partidoId: Long,
        eventos: List<EventoPartidoEntity>
    ) {
        eliminarEventosRemotosSincronizados(partidoId)
        eventos.forEach { evento ->
            insertarEventoRemotoSiNoExiste(evento)
            actualizarEventoRemoto(
                id = evento.id,
                partidoId = evento.partidoId,
                equipoId = evento.equipoId,
                equipoNombre = evento.equipoNombre,
                jugadorId = evento.jugadorId,
                jugadorNombre = evento.jugadorNombre,
                tipoEvento = evento.tipoEvento,
                minuto = evento.minuto,
                detalle = evento.detalle,
                jugadorSaleId = evento.jugadorSaleId,
                jugadorSaleNombre = evento.jugadorSaleNombre
            )
        }
    }

    @Query("SELECT * FROM eventos_partido WHERE partido_id = :partidoId ORDER BY minuto DESC")
    abstract suspend fun obtenerEventos(partidoId: Long): List<EventoPartidoEntity>

    @Query(
        "SELECT * FROM eventos_partido WHERE pendiente_sincronizacion = 1 ORDER BY rowid ASC"
    )
    abstract suspend fun obtenerEventosPendientes(): List<EventoPartidoEntity>

    @Query("UPDATE eventos_partido SET pendiente_sincronizacion = 0 WHERE id = :eventoId")
    abstract suspend fun marcarSincronizado(eventoId: String)

    @Query(
        "SELECT EXISTS(SELECT 1 FROM eventos_partido WHERE id = :eventoId AND pendiente_sincronizacion = 1)"
    )
    abstract suspend fun estaPendiente(eventoId: String): Boolean

    @Query("DELETE FROM eventos_partido WHERE id = :eventoId")
    abstract suspend fun eliminarEvento(eventoId: String)
}
