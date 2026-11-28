package com.example.sportproapp.presentation.campeonatos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sportproapp.data.model.CampeonatoResumen
import com.example.sportproapp.data.remote.supabase.CampeonatoRepository
import com.example.sportproapp.data.session.UserSessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface CampeonatosUiState {
    object Loading : CampeonatosUiState
    data class Success(val campeonatos: List<CampeonatoResumen>) : CampeonatosUiState
    data class Error(val message: String) : CampeonatosUiState
}

// 10.01 Campeonatos: tercera pestaña de Partidos, visible para todos los roles
class CampeonatosViewModel(
    private val repository: CampeonatoRepository = CampeonatoRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<CampeonatosUiState>(CampeonatosUiState.Loading)
    val uiState: StateFlow<CampeonatosUiState> = _uiState.asStateFlow()

    fun cargarCampeonatos() {
        if (_uiState.value !is CampeonatosUiState.Success) {
            _uiState.value = CampeonatosUiState.Loading
        }
        viewModelScope.launch {
            repository.getCampeonatos(UserSessionManager.getAcademiaId()).fold(
                onSuccess = { lista -> _uiState.value = CampeonatosUiState.Success(lista) },
                onFailure = { ex ->
                    _uiState.value = CampeonatosUiState.Error(ex.message ?: "No se pudieron cargar los campeonatos")
                }
            )
        }
    }
}
