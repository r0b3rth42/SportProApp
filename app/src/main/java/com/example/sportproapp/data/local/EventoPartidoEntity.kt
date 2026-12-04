package com.example.sportproapp.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.sportproapp.data.model.EventoPartido
import com.example.sportproapp.data.model.EventoPartidoUI
import com.example.sportproapp.data.model.TipoEvento

@Entity(tableName = "eventos_partido")
data class EventoPartidoEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "partido_id")
    val partidoId: Long,
    @ColumnInfo(name = "equipo_id")
    val equipoId: String,
    @ColumnInfo(name = "equipo_nombre")
    val equipoNombre: String,
    @ColumnInfo(name = "jugador_id")
    val jugadorId: String?,
    @ColumnInfo(name = "jugador_nombre")
    val jugadorNombre: String?,
    @ColumnInfo(name = "tipo_evento")
    val tipoEvento: String,
    @ColumnInfo(name = "minuto")
    val minuto: Int,
    @ColumnInfo(name = "detalle")
    val detalle: String?,
    @ColumnInfo(name = "jugador_sale_id")
    val jugadorSaleId: String?,
    @ColumnInfo(name = "jugador_sale_nombre")
    val jugadorSaleNombre: String?,
    @ColumnInfo(name = "pendiente_sincronizacion")
    val pendienteSincronizacion: Boolean
) {
    fun toUi() = EventoPartidoUI(
        id = id,
        partidoId = partidoId,
        equipoId = equipoId,
        equipoNombre = equipoNombre,
        jugadorId = jugadorId,
        jugadorNombre = jugadorNombre,
        jugadorDorsal = null,
        tipoEvento = TipoEvento.fromString(tipoEvento),
        minuto = minuto,
        detalle = detalle,
        jugadorSaleId = jugadorSaleId,
        jugadorSaleNombre = jugadorSaleNombre,
        pendienteSincronizacion = pendienteSincronizacion
    )

    fun toRemoteModel() = EventoPartido(
        id = id,
        partidoId = partidoId,
        equipoId = equipoId,
        jugadorId = jugadorId,
        tipoEvento = tipoEvento,
        minuto = minuto,
        detalle = detalle,
        jugadorSaleId = jugadorSaleId
    )

    companion object {
        fun pending(
            evento: EventoPartido,
            equipoNombre: String,
            jugadorNombre: String?,
            jugadorSaleNombre: String?
        ) = EventoPartidoEntity(
            id = requireNotNull(evento.id),
            partidoId = evento.partidoId,
            equipoId = evento.equipoId,
            equipoNombre = equipoNombre,
            jugadorId = evento.jugadorId,
            jugadorNombre = jugadorNombre,
            tipoEvento = evento.tipoEvento,
            minuto = evento.minuto,
            detalle = evento.detalle,
            jugadorSaleId = evento.jugadorSaleId,
            jugadorSaleNombre = jugadorSaleNombre,
            pendienteSincronizacion = true
        )

        fun fromRemote(evento: EventoPartidoUI) = EventoPartidoEntity(
            id = evento.id,
            partidoId = evento.partidoId,
            equipoId = evento.equipoId,
            equipoNombre = evento.equipoNombre,
            jugadorId = evento.jugadorId,
            jugadorNombre = evento.jugadorNombre,
            tipoEvento = evento.tipoEvento.name,
            minuto = evento.minuto,
            detalle = evento.detalle,
            jugadorSaleId = evento.jugadorSaleId,
            jugadorSaleNombre = evento.jugadorSaleNombre,
            pendienteSincronizacion = false
        )
    }
}
