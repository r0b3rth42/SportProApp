package com.example.sportproapp.presentation.campeonatos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sportproapp.data.model.AppPermission
import com.example.sportproapp.data.model.NuevoCampeonato
import com.example.sportproapp.data.model.Sede
import com.example.sportproapp.data.model.hasPermission
import com.example.sportproapp.data.remote.supabase.CampeonatoRepository
import com.example.sportproapp.data.remote.supabase.SedeRepository
import com.example.sportproapp.data.session.UserSessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface PublicarCampeonatoUiState {
    object Idle : PublicarCampeonatoUiState
    object Loading : PublicarCampeonatoUiState
    data class Success(val campeonatoId: Long) : PublicarCampeonatoUiState
    data class Error(val message: String) : PublicarCampeonatoUiState
}

// 10.03 Publicar campeonato: lo organiza el administrador de un club
class PublicarCampeonatoViewModel(
    private val repository: CampeonatoRepository = CampeonatoRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<PublicarCampeonatoUiState>(PublicarCampeonatoUiState.Idle)
    val uiState: StateFlow<PublicarCampeonatoUiState> = _uiState.asStateFlow()

    private val _sedes = MutableStateFlow<List<Sede>>(emptyList())
    val sedes: StateFlow<List<Sede>> = _sedes.asStateFlow()

    init {
        cargarSedes()
    }

    private fun cargarSedes() {
        val academiaId = UserSessionManager.getAcademiaId() ?: return
        viewModelScope.launch {
            val sedesDelClub = SedeRepository.getSedes(academiaId).getOrDefault(emptyList())
            // Si el club no tiene sedes registradas se ofrecen todas, igual que al crear un partido
            _sedes.value = sedesDelClub.ifEmpty { SedeRepository.getSedes().getOrDefault(emptyList()) }
        }
    }

    fun publicar(
        nombre: String,
        categoria: String,
        cupos: Int,
        cierreMs: Long?,
        montoTexto: String,
        premioTexto: String,
        sede: Sede?,
        bases: String
    ) {
        val usuario = UserSessionManager.getCurrentUser()
        val academiaId = usuario?.academiaId
        val monto = montoTexto.replace(",", ".").trim().toDoubleOrNull()
        val premio = premioTexto.replace(",", ".").trim().toDoubleOrNull()

        val error = when {
            usuario == null || academiaId.isNullOrEmpty() -> "No se encontró academia asociada en la sesión."
            !usuario.hasPermission(AppPermission.PUBLICAR_CAMPEONATO) -> "Solo el administrador del club puede publicar campeonatos"
            nombre.isBlank() -> "Ingresa el nombre del campeonato"
            cierreMs == null -> "Selecciona el cierre de inscripción"
            cierreMs <= System.currentTimeMillis() -> "El cierre de inscripción debe ser una fecha futura"
            monto == null || monto < 0 -> "Ingresa un monto de inscripción válido"
            premio == null || premio < 0 -> "Ingresa un premio válido"
            sede == null -> "Selecciona la sede"
            else -> null
        }
        if (error != null) {
            _uiState.value = PublicarCampeonatoUiState.Error(error)
            return
        }

        _uiState.value = PublicarCampeonatoUiState.Loading
        viewModelScope.launch {
            repository.publicar(
                datos = NuevoCampeonato(
                    nombre = nombre,
                    categoria = categoria,
                    cupos = cupos,
                    cierreMs = cierreMs!!,
                    monto = monto!!,
                    premio = premio!!,
                    sedeId = sede!!.id,
                    bases = bases
                ),
                academiaId = academiaId!!,
                usuarioId = usuario!!.uid
            ).fold(
                onSuccess = { id -> _uiState.value = PublicarCampeonatoUiState.Success(id) },
                onFailure = { ex ->
                    _uiState.value = PublicarCampeonatoUiState.Error(ex.message ?: "No se pudo publicar el campeonato")
                }
            )
        }
    }

    fun resetState() {
        _uiState.value = PublicarCampeonatoUiState.Idle
    }
}
