package com.example.sportproapp.presentation.partidos

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sportproapp.data.model.EventoPartidoUI
import com.example.sportproapp.data.model.PartidoConDetalles
import com.example.sportproapp.data.model.TipoEvento
import com.example.sportproapp.data.remote.supabase.DesafioPartidoRepository
import com.example.sportproapp.data.remote.supabase.EventoPartidoRepository
import com.example.sportproapp.data.remote.supabase.PartidoRealtimeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EstadisticasPartido(
    val tirosLocal: Int = 0,
    val tirosVisitante: Int = 0,
    val cornersLocal: Int = 0,
    val cornersVisitante: Int = 0,
    val faltasLocal: Int = 0,
    val faltasVisitante: Int = 0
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

    private val _uiState = MutableStateFlow<LineaDeTiempoUiState>(LineaDeTiempoUiState.Loading)
    val uiState: StateFlow<LineaDeTiempoUiState> = _uiState.asStateFlow()
    private var partidoIdActual: Long? = null
    private var realtimeJob: Job? = null

    fun cargarDatos(partidoId: Long) {
        if (partidoIdActual != partidoId) {
            realtimeJob?.cancel()
            partidoIdActual = partidoId
            realtimeJob = viewModelScope.launch {
                PartidoRealtimeRepository.escucharCambios(partidoId) {
                    cargarDatosActualizados(partidoId)
                }
            }
        }
        viewModelScope.launch {
            _uiState.value = LineaDeTiempoUiState.Loading
            cargarDatosActualizados(partidoId)
        }
    }

    fun refrescarDatos(partidoId: Long) {
        if (_uiState.value !is LineaDeTiempoUiState.Success) return
        viewModelScope.launch {
            cargarDatosActualizados(partidoId)
        }
    }

    private suspend fun cargarDatosActualizados(partidoId: Long) {
        try {
            val partido = DesafioPartidoRepository.getPartidoConDetallesById(partidoId)
                .getOrElse { throw it }
            val eventos = EventoPartidoRepository.getEventosPartido(partidoId)
                .getOrElse { throw it }
            val marcador = partido.copy(
                golesLocal = eventos.count {
                    it.tipoEvento == TipoEvento.GOL && it.equipoId == partido.equipoLocalId
                },
                golesVisitante = eventos.count {
                    it.tipoEvento == TipoEvento.GOL && it.equipoId == partido.equipoVisitanteId
                }
            )

            _uiState.value = LineaDeTiempoUiState.Success(
                partido = marcador,
                eventos = eventos,
                estadisticas = calcularEstadisticas(partido, eventos)
            )
        } catch (e: Exception) {
            Log.e("LineaDeTiempoViewModel", "Error al cargar línea de tiempo para partido $partidoId", e)
            if (_uiState.value !is LineaDeTiempoUiState.Success) {
                _uiState.value = LineaDeTiempoUiState.Error(
                    e.localizedMessage ?: "No se pudo cargar el marcador del partido."
                )
            }
        }
    }

    private fun calcularEstadisticas(
        partido: PartidoConDetalles,
        eventos: List<EventoPartidoUI>
    ): EstadisticasPartido {
        return EstadisticasPartido(
            tirosLocal = eventos.count {
                it.equipoId == partido.equipoLocalId && it.tipoEvento == TipoEvento.TIRO
            },
            tirosVisitante = eventos.count {
                it.equipoId == partido.equipoVisitanteId && it.tipoEvento == TipoEvento.TIRO
            },
            cornersLocal = eventos.count {
                it.equipoId == partido.equipoLocalId && it.tipoEvento == TipoEvento.CORNER
            },
            cornersVisitante = eventos.count {
                it.equipoId == partido.equipoVisitanteId && it.tipoEvento == TipoEvento.CORNER
            },
            faltasLocal = eventos.count {
                it.equipoId == partido.equipoLocalId && it.tipoEvento == TipoEvento.FALTA
            },
            faltasVisitante = eventos.count {
                it.equipoId == partido.equipoVisitanteId && it.tipoEvento == TipoEvento.FALTA
            }
        )
    }
}
