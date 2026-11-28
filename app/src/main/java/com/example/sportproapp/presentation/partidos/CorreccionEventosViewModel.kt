package com.example.sportproapp.presentation.partidos

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sportproapp.data.model.EventoPartidoUI
import com.example.sportproapp.data.model.PartidoConDetalles
import com.example.sportproapp.data.remote.supabase.DesafioPartidoRepository
import com.example.sportproapp.data.remote.supabase.EventoPartidoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ItemAuditoria(
    val hora: String,
    val descripcion: String
)

sealed interface CorreccionEventosUiState {
    object Loading : CorreccionEventosUiState
    data class Success(
        val partido: PartidoConDetalles,
        val eventos: List<EventoPartidoUI>,
        val auditoria: List<ItemAuditoria>
    ) : CorreccionEventosUiState
    data class Error(val message: String) : CorreccionEventosUiState
}

class CorreccionEventosViewModel(
    private val desafioRepository: DesafioPartidoRepository = DesafioPartidoRepository,
    private val eventoRepository: EventoPartidoRepository = EventoPartidoRepository
) : ViewModel() {

    private companion object {
        private const val TAG = "CorreccionEventosVM"
    }

    private val _uiState = MutableStateFlow<CorreccionEventosUiState>(CorreccionEventosUiState.Loading)
    val uiState: StateFlow<CorreccionEventosUiState> = _uiState.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _operationMessage = MutableStateFlow<String?>(null)
    val operationMessage: StateFlow<String?> = _operationMessage.asStateFlow()

    fun cargarDatos(partidoId: Long) {
        _uiState.value = CorreccionEventosUiState.Loading
        viewModelScope.launch {
            try {
                cargarDatosActualizados(partidoId)
            } catch (e: Exception) {
                Log.e(TAG, "Error al cargar corrección de eventos", e)
                _uiState.value = CorreccionEventosUiState.Error(
                    e.localizedMessage ?: "No se pudieron cargar los eventos y su auditoría."
                )
            }
        }
    }

    fun eliminarEvento(evento: EventoPartidoUI) {
        if (_isProcessing.value) return
        _isProcessing.value = true
        viewModelScope.launch {
            try {
                eventoRepository.eliminarEvento(evento.id).getOrElse { throw it }
                cargarDatosActualizados(evento.partidoId)
                _operationMessage.value = "Evento eliminado."
            } catch (e: Exception) {
                Log.e(TAG, "Error al eliminar evento", e)
                _operationMessage.value = e.localizedMessage ?: "No se pudo eliminar el evento."
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun editarEvento(evento: EventoPartidoUI, nuevoMinuto: Int, nuevoDetalle: String) {
        if (_isProcessing.value) return
        if (nuevoMinuto < 0) {
            _operationMessage.value = "El minuto no puede ser negativo."
            return
        }
        _isProcessing.value = true
        viewModelScope.launch {
            try {
                eventoRepository.actualizarEvento(
                    eventoId = evento.id,
                    minuto = nuevoMinuto,
                    detalle = nuevoDetalle
                ).getOrElse { throw it }
                cargarDatosActualizados(evento.partidoId)
                _operationMessage.value = "Evento actualizado."
            } catch (e: Exception) {
                Log.e(TAG, "Error al editar evento", e)
                _operationMessage.value = e.localizedMessage ?: "No se pudo actualizar el evento."
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun consumirMensaje() {
        _operationMessage.value = null
    }

    private suspend fun cargarDatosActualizados(partidoId: Long) {
        val partido = desafioRepository.getPartidoConDetallesById(partidoId).getOrElse { throw it }
        val eventos = eventoRepository.getEventosPartido(partidoId).getOrElse { throw it }
        val auditoria = eventoRepository.getAuditoriaPartido(partidoId).getOrElse { throw it }
            .map { registro ->
                val hora = registro.createdAt.substringAfter('T').take(5).ifBlank { registro.createdAt }
                val actor = registro.actorId?.let { " por $it" } ?: ""
                ItemAuditoria(hora, "${registro.descripcion}$actor")
            }

        _uiState.value = CorreccionEventosUiState.Success(
            partido = partido,
            eventos = eventos,
            auditoria = auditoria
        )
    }
}
