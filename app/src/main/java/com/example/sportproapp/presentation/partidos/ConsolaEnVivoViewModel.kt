package com.example.sportproapp.presentation.partidos

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sportproapp.data.model.EventoPartido
import com.example.sportproapp.data.model.EventoPartidoUI
import com.example.sportproapp.data.model.JugadorConUsuario
import com.example.sportproapp.data.model.PartidoConDetalles
import com.example.sportproapp.data.model.TipoEvento
import com.example.sportproapp.data.remote.supabase.DesafioPartidoRepository
import com.example.sportproapp.data.remote.supabase.EventoPartidoRepository
import com.example.sportproapp.data.remote.supabase.PartidoRealtimeRepository
import com.example.sportproapp.data.remote.supabase.CampeonatoRepository
import com.example.sportproapp.data.remote.supabase.UsuarioRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed class ConsolaEnVivoUiState {
    object Loading : ConsolaEnVivoUiState()
    data class Success(val partido: PartidoConDetalles) : ConsolaEnVivoUiState()
    data class Error(val message: String) : ConsolaEnVivoUiState()
}

class ConsolaEnVivoViewModel : ViewModel() {

    private val TAG = "ConsolaEnVivoViewModel"

    private val _uiState = MutableStateFlow<ConsolaEnVivoUiState>(ConsolaEnVivoUiState.Loading)
    val uiState: StateFlow<ConsolaEnVivoUiState> = _uiState.asStateFlow()

    private val _equipoSeleccionadoId = MutableStateFlow<String>("")
    val equipoSeleccionadoId: StateFlow<String> = _equipoSeleccionadoId.asStateFlow()

    private val _cronometroSegundos = MutableStateFlow<Int>(0)
    val cronometroSegundos: StateFlow<Int> = _cronometroSegundos.asStateFlow()

    private val _isTimerRunning = MutableStateFlow<Boolean>(false)
    val isTimerRunning: StateFlow<Boolean> = _isTimerRunning.asStateFlow()

    private val _eventos = MutableStateFlow<List<EventoPartidoUI>>(emptyList())
    val eventos: StateFlow<List<EventoPartidoUI>> = _eventos.asStateFlow()

    private val _jugadoresLocal = MutableStateFlow<List<JugadorConUsuario>>(emptyList())
    val jugadoresLocal: StateFlow<List<JugadorConUsuario>> = _jugadoresLocal.asStateFlow()

    private val _jugadoresVisitante = MutableStateFlow<List<JugadorConUsuario>>(emptyList())
    val jugadoresVisitante: StateFlow<List<JugadorConUsuario>> = _jugadoresVisitante.asStateFlow()

    private val _isProcessingAction = MutableStateFlow<Boolean>(false)
    val isProcessingAction: StateFlow<Boolean> = _isProcessingAction.asStateFlow()

    private var timerJob: Job? = null
    private var realtimeJob: Job? = null
    private var partidoIdActual: Long = 0L
    private var timerInitializedForPartidoId: Long? = null

    fun cargarDatos(partidoId: Long) {
        if (partidoIdActual != partidoId) {
            pauseTimer()
            realtimeJob?.cancel()
            _cronometroSegundos.value = 0
            timerInitializedForPartidoId = null
        }
        partidoIdActual = partidoId
        if (realtimeJob?.isActive != true) {
            realtimeJob = viewModelScope.launch {
                PartidoRealtimeRepository.escucharCambios(partidoId) {
                    cargarEventos()
                    refrescarPartido()
                }
            }
        }
        viewModelScope.launch {
            _uiState.value = ConsolaEnVivoUiState.Loading
            try {
                val partido = DesafioPartidoRepository.getPartidoConDetallesById(partidoId)
                    .getOrElse { throw it }
                _uiState.value = ConsolaEnVivoUiState.Success(partido)
                if (_equipoSeleccionadoId.value !in setOf(partido.equipoLocalId, partido.equipoVisitanteId)) {
                    _equipoSeleccionadoId.value = partido.equipoLocalId
                }

                // Partido de campeonato: se listan los jugadores que cada club lleva al campeonato
                val planteles = CampeonatoRepository.getPlantelesDePartido(partidoId)
                if (planteles != null) {
                    _jugadoresLocal.value = planteles[partido.equipoLocalId].orEmpty()
                    _jugadoresVisitante.value = planteles[partido.equipoVisitanteId].orEmpty()
                } else {
                    if (partido.equipoLocalId.isNotBlank()) {
                        UsuarioRepository.getJugadoresConEquipoConUsuario(partido.equipoLocalId)
                            .onSuccess { lista -> _jugadoresLocal.value = lista }
                            .onFailure { Log.e(TAG, "Error al cargar jugadores locales", it) }
                    }
                    if (partido.equipoVisitanteId.isNotBlank()) {
                        UsuarioRepository.getJugadoresConEquipoConUsuario(partido.equipoVisitanteId)
                            .onSuccess { lista -> _jugadoresVisitante.value = lista }
                            .onFailure { Log.e(TAG, "Error al cargar jugadores visitantes", it) }
                    }
                }

                val listaEventos = EventoPartidoRepository.getEventosPartido(partidoId)
                    .getOrElse { throw it }
                _eventos.value = listaEventos
                _uiState.value = ConsolaEnVivoUiState.Success(conMarcadorDesdeEventos(partido, listaEventos))
                if (timerInitializedForPartidoId != partidoId && !_isTimerRunning.value) {
                    _cronometroSegundos.value = if (partido.estado.uppercase() == "EN_CURSO") {
                        (listaEventos.maxOfOrNull { it.minuto } ?: 0) * 60
                    } else {
                        0
                    }
                    timerInitializedForPartidoId = partidoId
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error al cargar datos del partido $partidoId", e)
                _uiState.value = ConsolaEnVivoUiState.Error(e.localizedMessage ?: "Error inesperado")
            }
        }
    }

    private suspend fun cargarEventos() {
        if (partidoIdActual == 0L) return
        EventoPartidoRepository.getEventosPartido(partidoIdActual)
            .onSuccess { lista -> _eventos.value = lista }
            .onFailure { error ->
                Log.e(TAG, "Error al cargar eventos", error)
            }
    }

    fun seleccionarEquipo(equipoId: String) {
        _equipoSeleccionadoId.value = equipoId
    }

    fun toggleTimer() {
        if (_isTimerRunning.value) {
            pauseTimer()
        } else {
            startTimer()
        }
    }

    fun startTimer() {
        _isTimerRunning.value = true
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _isTimerRunning.value) {
                delay(1000L)
                _cronometroSegundos.value += 1
            }
        }
    }

    fun pauseTimer() {
        _isTimerRunning.value = false
        timerJob?.cancel()
    }

    fun iniciarPartido(onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            _isProcessingAction.value = true
            try {
                DesafioPartidoRepository.actualizarEstadoPartido(partidoIdActual, "EN_CURSO").fold(
                    onSuccess = {
                        _cronometroSegundos.value = 0
                        startTimer()
                        refrescarPartido()
                        onSuccess()
                    },
                    onFailure = { error ->
                        onError(error.localizedMessage ?: "No se pudo iniciar el partido")
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error al iniciar el partido", e)
                onError(e.localizedMessage ?: "No se pudo iniciar el partido")
            } finally {
                _isProcessingAction.value = false
            }
        }
    }

    fun finalizarPartido(onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            _isProcessingAction.value = true
            try {
                DesafioPartidoRepository.actualizarEstadoPartido(partidoIdActual, "FINALIZADO").fold(
                    onSuccess = {
                        pauseTimer()
                        refrescarPartido()
                        onSuccess()
                    },
                    onFailure = { error ->
                        onError(error.localizedMessage ?: "No se pudo finalizar el partido")
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error al finalizar el partido", e)
                onError(e.localizedMessage ?: "No se pudo finalizar el partido")
            } finally {
                _isProcessingAction.value = false
            }
        }
    }

    fun registrarEvento(
        tipoEvento: TipoEvento,
        jugadorId: String?,
        minuto: Int,
        detalle: String?,
        jugadorSaleId: String?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val partidoActual = (_uiState.value as? ConsolaEnVivoUiState.Success)?.partido
        if (partidoActual?.estado?.uppercase() != "EN_CURSO") {
            onError("El partido debe estar en curso para registrar eventos")
            return
        }
        val equipoId = _equipoSeleccionadoId.value
        if (equipoId.isBlank()) {
            onError("Por favor selecciona un equipo antes de registrar el suceso")
            return
        }

        viewModelScope.launch {
            _isProcessingAction.value = true
            try {
                val nuevoEvento = EventoPartido(
                    partidoId = partidoIdActual,
                    equipoId = equipoId,
                    jugadorId = jugadorId.takeIf { !it.isNullOrBlank() },
                    tipoEvento = tipoEvento.name,
                    minuto = minuto,
                    detalle = detalle?.takeIf { it.isNotBlank() },
                    jugadorSaleId = jugadorSaleId.takeIf { !it.isNullOrBlank() }
                )

                val jugadores = _jugadoresLocal.value + _jugadoresVisitante.value
                val nombreJugador = jugadores.firstOrNull { it.usuario.id == jugadorId }?.usuario?.name
                val nombreJugadorSale =
                    jugadores.firstOrNull { it.usuario.id == jugadorSaleId }?.usuario?.name
                val nombreEquipo = when (equipoId) {
                    partidoActual.equipoLocalId -> partidoActual.equipoLocalNombre
                    partidoActual.equipoVisitanteId -> partidoActual.equipoVisitanteNombre
                    else -> "Equipo"
                }
                val result = EventoPartidoRepository.guardarEvento(
                    evento = nuevoEvento,
                    equipoNombre = nombreEquipo,
                    jugadorNombre = nombreJugador,
                    jugadorSaleNombre = nombreJugadorSale
                )
                result.fold(
                    onSuccess = {
                        cargarEventos()
                        // Refrescar el marcador del partido
                        refrescarPartido()
                        onSuccess()
                    },
                    onFailure = { ex ->
                        onError(ex.localizedMessage ?: "Error al guardar el suceso")
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error al registrar evento", e)
                onError(e.localizedMessage ?: "Error al registrar suceso")
            } finally {
                _isProcessingAction.value = false
            }
        }
    }

    fun eliminarEvento(eventoUI: EventoPartidoUI, onFinish: (String?) -> Unit) {
        viewModelScope.launch {
            _isProcessingAction.value = true
            try {
                EventoPartidoRepository.eliminarEvento(eventoUI.id).fold(
                    onSuccess = {
                        cargarEventos()
                        refrescarPartido()
                        onFinish(null)
                    },
                    onFailure = { error ->
                        Log.e(TAG, "Error al eliminar evento", error)
                        onFinish(error.localizedMessage ?: "No se pudo eliminar el evento.")
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error al eliminar evento", e)
                onFinish(e.localizedMessage ?: "No se pudo eliminar el evento.")
            } finally {
                _isProcessingAction.value = false
            }
        }
    }

    private suspend fun refrescarPartido() {
        if (partidoIdActual == 0L) return
        DesafioPartidoRepository.getPartidoConDetallesById(partidoIdActual)
            .onSuccess { partido ->
                _uiState.value = ConsolaEnVivoUiState.Success(
                    conMarcadorDesdeEventos(partido, _eventos.value)
                )
            }
    }

    private fun conMarcadorDesdeEventos(
        partido: PartidoConDetalles,
        eventos: List<EventoPartidoUI>
    ): PartidoConDetalles = partido.copy(
        golesLocal = eventos.count {
            it.tipoEvento == TipoEvento.GOL && it.equipoId == partido.equipoLocalId
        },
        golesVisitante = eventos.count {
            it.tipoEvento == TipoEvento.GOL && it.equipoId == partido.equipoVisitanteId
        }
    )

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        realtimeJob?.cancel()
    }
}
