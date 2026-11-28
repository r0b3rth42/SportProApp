package com.example.sportproapp.presentation.partidos

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sportproapp.data.model.EventoPartidoUI
import com.example.sportproapp.data.model.PartidoConDetalles
import com.example.sportproapp.data.model.TipoEvento
import com.example.sportproapp.data.remote.supabase.DesafioPartidoRepository
import com.example.sportproapp.data.remote.supabase.EventoPartidoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EstadisticasPartido(
    val posesionLocal: Int = 58,
    val posesionVisitante: Int = 42,
    val tirosPuertaLocal: Int = 8,
    val tirosPuertaVisitante: Int = 4,
    val cornersLocal: Int = 5,
    val cornersVisitante: Int = 3,
    val faltasLocal: Int = 11,
    val faltasVisitante: Int = 14
)

sealed class LineaDeTiempoUiState {
    object Loading : LineaDeTiempoUiState()
    data class Success(
        val partido: PartidoConDetalles,
        val eventos: List<EventoPartidoUI>,
        val estadisticas: EstadisticasPartido
    ) : LineaDeTiempoUiState()
    data class Error(val message: String) : LineaDeTiempoUiState()
}

class LineaDeTiempoViewModel : ViewModel() {

    private val TAG = "LineaDeTiempoViewModel"

    private val _uiState = MutableStateFlow<LineaDeTiempoUiState>(LineaDeTiempoUiState.Loading)
    val uiState: StateFlow<LineaDeTiempoUiState> = _uiState.asStateFlow()

    fun cargarDatos(partidoId: Long) {
        viewModelScope.launch {
            _uiState.value = LineaDeTiempoUiState.Loading
            try {
                if (partidoId == 0L) {
                    // Cargar datos por defecto para prueba/demostración
                    val partidoDefault = PartidoConDetalles(
                        id = 0L,
                        tipoPartido = "AMISTOSO",
                        fecha = "Hoy",
                        hora = "19:00",
                        estado = "EN_CURSO",
                        equipoLocalNombre = "Tigres",
                        golesLocal = 2,
                        equipoVisitanteNombre = "Atlas",
                        golesVisitante = 1
                    )
                    _uiState.value = LineaDeTiempoUiState.Success(
                        partido = partidoDefault,
                        eventos = emptyList(),
                        estadisticas = EstadisticasPartido()
                    )
                    return@launch
                }

                val resultPartido = DesafioPartidoRepository.getPartidoConDetallesById(partidoId)
                resultPartido.fold(
                    onSuccess = { partido ->
                        val resultEventos = EventoPartidoRepository.getEventosPartido(partidoId)
                        val eventosList = resultEventos.getOrDefault(emptyList())

                        val estadisticas = calcularEstadisticas(partido, eventosList)
                        _uiState.value = LineaDeTiempoUiState.Success(
                            partido = partido,
                            eventos = eventosList,
                            estadisticas = estadisticas
                        )
                    },
                    onFailure = { ex ->
                        // Fallback con partido simulado
                        val partidoFallback = PartidoConDetalles(
                            id = partidoId,
                            tipoPartido = "AMISTOSO",
                            fecha = "Hoy",
                            hora = "19:00",
                            estado = "EN_CURSO",
                            equipoLocalNombre = "Tigres",
                            golesLocal = 2,
                            equipoVisitanteNombre = "Atlas",
                            golesVisitante = 1
                        )
                        _uiState.value = LineaDeTiempoUiState.Success(
                            partido = partidoFallback,
                            eventos = emptyList(),
                            estadisticas = EstadisticasPartido()
                        )
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error al cargar línea de tiempo para partido $partidoId", e)
                _uiState.value = LineaDeTiempoUiState.Error(e.localizedMessage ?: "Error inesperado")
            }
        }
    }

    private fun calcularEstadisticas(partido: PartidoConDetalles, eventos: List<EventoPartidoUI>): EstadisticasPartido {
        if (eventos.isEmpty()) {
            return EstadisticasPartido()
        }

        val localId = partido.equipoLocalId
        val visitanteId = partido.equipoVisitanteId

        val tirosLocal = eventos.count { it.equipoId == localId && (it.tipoEvento == TipoEvento.TIRO || it.tipoEvento == TipoEvento.GOL) }
        val tirosVisitante = eventos.count { it.equipoId == visitanteId && (it.tipoEvento == TipoEvento.TIRO || it.tipoEvento == TipoEvento.GOL) }

        val cornersLocal = eventos.count { it.equipoId == localId && it.tipoEvento == TipoEvento.CORNER }
        val cornersVisitante = eventos.count { it.equipoId == visitanteId && it.tipoEvento == TipoEvento.CORNER }

        val faltasLocal = eventos.count { it.equipoId == localId && (it.tipoEvento == TipoEvento.FALTA || it.tipoEvento == TipoEvento.TARJETA_AMARILLA || it.tipoEvento == TipoEvento.TARJETA_ROJA) }
        val faltasVisitante = eventos.count { it.equipoId == visitanteId && (it.tipoEvento == TipoEvento.FALTA || it.tipoEvento == TipoEvento.TARJETA_AMARILLA || it.tipoEvento == TipoEvento.TARJETA_ROJA) }

        val totalAccionesLocal = (tirosLocal + cornersLocal + faltasLocal).coerceAtLeast(1)
        val totalAccionesVisitante = (tirosVisitante + cornersVisitante + faltasVisitante).coerceAtLeast(1)
        val totalAcciones = totalAccionesLocal + totalAccionesVisitante

        val posLocal = ((totalAccionesLocal.toDouble() / totalAcciones) * 100).toInt().coerceIn(20, 80)
        val posVisitante = 100 - posLocal

        return EstadisticasPartido(
            posesionLocal = if (eventos.isNotEmpty()) posLocal else 58,
            posesionVisitante = if (eventos.isNotEmpty()) posVisitante else 42,
            tirosPuertaLocal = if (tirosLocal > 0) tirosLocal else 8,
            tirosPuertaVisitante = if (tirosVisitante > 0) tirosVisitante else 4,
            cornersLocal = if (cornersLocal > 0) cornersLocal else 5,
            cornersVisitante = if (cornersVisitante > 0) cornersVisitante else 3,
            faltasLocal = if (faltasLocal > 0) faltasLocal else 11,
            faltasVisitante = if (faltasVisitante > 0) faltasVisitante else 14
        )
    }
}
