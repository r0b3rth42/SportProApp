package com.example.sportproapp.presentation.campeonatos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sportproapp.data.model.AppPermission
import com.example.sportproapp.data.model.CampeonatoDetalle
import com.example.sportproapp.data.model.CampeonatoLlave
import com.example.sportproapp.data.model.JugadorCandidato
import com.example.sportproapp.data.model.JugadorConUsuario
import com.example.sportproapp.data.model.MetodoPago
import com.example.sportproapp.data.model.hasPermission
import com.example.sportproapp.data.remote.supabase.AcademiaRepository
import com.example.sportproapp.data.remote.supabase.CampeonatoRepository
import com.example.sportproapp.data.session.UserSessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface CampeonatoDetalleUiState {
    object Loading : CampeonatoDetalleUiState
    data class Success(val detalle: CampeonatoDetalle) : CampeonatoDetalleUiState
    data class Error(val message: String) : CampeonatoDetalleUiState
}

// Pantalla del campeonato (10.04 a 10.14) y cierre con sorteo (10.10)
class CampeonatoDetalleViewModel(
    private val repository: CampeonatoRepository = CampeonatoRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<CampeonatoDetalleUiState>(CampeonatoDetalleUiState.Loading)
    val uiState: StateFlow<CampeonatoDetalleUiState> = _uiState.asStateFlow()

    // true mientras se ejecuta una acción (inscribir, sortear, iniciar partido...)
    private val _procesando = MutableStateFlow(false)
    val procesando: StateFlow<Boolean> = _procesando.asStateFlow()

    // Mensaje de una sola vez para mostrar en un Toast
    private val _mensaje = MutableStateFlow<String?>(null)
    val mensaje: StateFlow<String?> = _mensaje.asStateFlow()

    private val _miClubNombre = MutableStateFlow("mi club")
    val miClubNombre: StateFlow<String> = _miClubNombre.asStateFlow()

    // Jugadores que cada club lleva al campeonato (10.13), por id de club
    private val _jugadores = MutableStateFlow<Map<String, List<JugadorConUsuario>>>(emptyMap())
    val jugadores: StateFlow<Map<String, List<JugadorConUsuario>>> = _jugadores.asStateFlow()

    // 10.15 Jugadores de mi club que califican (null mientras carga)
    private val _candidatos = MutableStateFlow<List<JugadorCandidato>?>(null)
    val candidatos: StateFlow<List<JugadorCandidato>?> = _candidatos.asStateFlow()

    private var campeonatoId: Long = 0L
    private var recargando = false
    private var recargaPendiente = false

    val miAcademiaId: String? get() = UserSessionManager.getAcademiaId()

    // Solo el administrador del club publica, inscribe, sortea e inicia partidos
    val esAdministrador: Boolean
        get() = UserSessionManager.getCurrentUser().hasPermission(AppPermission.PUBLICAR_CAMPEONATO)

    init {
        cargarMiClub()
    }

    private fun cargarMiClub() {
        val academiaId = miAcademiaId ?: return
        viewModelScope.launch {
            AcademiaRepository.getAcademias().getOrNull()
                ?.firstOrNull { it.id == academiaId }
                ?.let { _miClubNombre.value = it.nombre }
        }
    }

    // silencioso = true recarga sin mostrar la pantalla de carga (reloj de los partidos)
    fun cargar(id: Long, silencioso: Boolean = false) {
        campeonatoId = id
        // Si ya hay una recarga en curso, se repite al terminar para no quedarse con datos viejos
        if (recargando) {
            recargaPendiente = true
            return
        }
        recargando = true
        if (!silencioso && _uiState.value !is CampeonatoDetalleUiState.Success) {
            _uiState.value = CampeonatoDetalleUiState.Loading
        }
        viewModelScope.launch {
            repository.getDetalle(id).fold(
                onSuccess = { detalle -> _uiState.value = CampeonatoDetalleUiState.Success(detalle) },
                onFailure = { ex ->
                    if (!silencioso || _uiState.value !is CampeonatoDetalleUiState.Success) {
                        _uiState.value = CampeonatoDetalleUiState.Error(ex.message ?: "No se pudo cargar el campeonato")
                    }
                }
            )
            recargando = false
            if (recargaPendiente) {
                recargaPendiente = false
                cargar(id, silencioso = true)
            }
        }
    }

    // 10.08 Inscribir mi club (pago simulado)
    fun inscribirMiClub(metodo: MetodoPago, onInscrito: () -> Unit) {
        val usuario = UserSessionManager.getCurrentUser()
        val academiaId = usuario?.academiaId
        if (usuario == null || academiaId.isNullOrEmpty() || !esAdministrador) {
            _mensaje.value = "Solo el administrador del club puede inscribirlo"
            return
        }
        ejecutar(
            accion = { repository.inscribirClub(campeonatoId, academiaId, usuario.uid, metodo) },
            alTerminar = { inscripcion ->
                _mensaje.value = "Club inscrito · ${inscripcion.numeroOperacion ?: "pago registrado"}"
                onInscrito()
            }
        )
    }

    // 10.15 Formar equipo del campeonato
    fun cargarCandidatos(id: Long) {
        val academiaId = miAcademiaId ?: return
        campeonatoId = id
        viewModelScope.launch {
            repository.getCandidatos(id, academiaId).fold(
                onSuccess = { _candidatos.value = it },
                onFailure = { ex ->
                    _candidatos.value = emptyList()
                    _mensaje.value = ex.message
                }
            )
        }
    }

    fun guardarPlantel(jugadorIds: List<String>, onGuardado: () -> Unit) {
        val academiaId = miAcademiaId ?: return
        ejecutar(
            accion = { repository.guardarPlantel(campeonatoId, academiaId, jugadorIds) },
            alTerminar = {
                _mensaje.value = "Equipo del campeonato guardado"
                onGuardado()
            }
        )
    }

    // 10.05 Modificar número de clubes
    fun modificarCupos(cupos: Int, onGuardado: () -> Unit) {
        val academiaId = miAcademiaId ?: return
        ejecutar(
            accion = { repository.modificarCupos(campeonatoId, cupos, academiaId) },
            alTerminar = {
                _mensaje.value = "Número de clubes actualizado"
                onGuardado()
            }
        )
    }

    // 10.04 Cancelar campeonato
    fun cancelar(onCancelado: () -> Unit) {
        val academiaId = miAcademiaId ?: return
        ejecutar(
            accion = { repository.cancelar(campeonatoId, academiaId) },
            alTerminar = {
                _mensaje.value = "Campeonato cancelado"
                onCancelado()
            }
        )
    }

    // 10.10 Sortear llaves e iniciar
    fun sortear(onSorteado: () -> Unit) {
        val academiaId = miAcademiaId ?: return
        ejecutar(
            accion = { repository.sortear(campeonatoId, academiaId) },
            alTerminar = {
                _mensaje.value = "Sorteo realizado. El campeonato inició."
                onSorteado()
            }
        )
    }

    // 10.12 Iniciar el partido de un cruce
    fun iniciarPartido(llave: CampeonatoLlave) {
        val academiaId = miAcademiaId ?: return
        val llaveId = llave.id ?: return
        ejecutar(
            accion = { repository.iniciarPartido(llaveId, academiaId) },
            alTerminar = { _mensaje.value = "Partido iniciado" }
        )
    }

    // 10.12 Ganador por penales de un partido que terminó empatado
    fun definirPorPenales(llave: CampeonatoLlave, ganadorAcademiaId: String) {
        val academiaId = miAcademiaId ?: return
        val llaveId = llave.id ?: return
        ejecutar(
            accion = { repository.definirPorPenales(llaveId, ganadorAcademiaId, academiaId) },
            alTerminar = { _mensaje.value = "Ganador registrado" }
        )
    }

    // 10.13 Jugadores que un club lleva al campeonato
    fun cargarJugadores(academiaId: String) {
        if (_jugadores.value.containsKey(academiaId)) return
        viewModelScope.launch {
            val lista = repository.getPlantel(campeonatoId, academiaId).getOrDefault(emptyList())
            _jugadores.value = _jugadores.value + (academiaId to lista)
        }
    }

    fun mensajeMostrado() {
        _mensaje.value = null
    }

    // Ejecuta una acción, muestra el error si falla y recarga el campeonato
    private fun <T> ejecutar(accion: suspend () -> Result<T>, alTerminar: (T) -> Unit) {
        if (_procesando.value) return
        _procesando.value = true
        viewModelScope.launch {
            accion().fold(
                onSuccess = { resultado -> alTerminar(resultado) },
                onFailure = { ex -> _mensaje.value = ex.message ?: "No se pudo completar la acción" }
            )
            _procesando.value = false
            cargar(campeonatoId, silencioso = true)
        }
    }
}
