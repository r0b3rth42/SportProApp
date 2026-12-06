package com.example.sportproapp.presentation.partidos

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.sportproapp.data.model.EventoPartidoUI
import com.example.sportproapp.data.model.PartidoConDetalles
import com.example.sportproapp.data.model.TipoEvento
import com.example.sportproapp.data.remote.supabase.DesafioPartidoRepository
import com.example.sportproapp.data.model.ResumenPartido
import com.example.sportproapp.data.remote.supabase.EventoPartidoRepository
import com.example.sportproapp.data.remote.supabase.ResumenPartidoRepository
import com.example.sportproapp.data.session.UserSessionManager
import com.example.sportproapp.data.resumen.ResumenGenerado
import com.example.sportproapp.data.resumen.ResumenPartidoGenerator
import com.example.sportproapp.presentation.auth.CardBorderColor
import com.example.sportproapp.presentation.auth.DarkBackground
import com.example.sportproapp.presentation.auth.DarkCardBackground
import com.example.sportproapp.presentation.auth.InputBackgroundColor
import com.example.sportproapp.presentation.auth.PrimaryLime
import com.example.sportproapp.presentation.auth.TextLight
import com.example.sportproapp.presentation.auth.TextMuted
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class JugadorDestacado(
    val nombre: String,
    val goles: Int,
    val asistencias: Int
)

sealed interface ResumenPartidoUiState {
    data object Loading : ResumenPartidoUiState
    data class Error(val message: String) : ResumenPartidoUiState
    data class Success(
        val partido: PartidoConDetalles,
        val eventos: List<EventoPartidoUI>,
        val resumen: String,
        val jugadorDestacado: JugadorDestacado?,
        val aprobado: Boolean = false,
        val regeneracionesRestantes: Int = ResumenPartidoRepository.MAX_REGENERACIONES
    ) : ResumenPartidoUiState
}

class ResumenPartidoIaViewModel : ViewModel() {
    private val _uiState = MutableStateFlow<ResumenPartidoUiState>(ResumenPartidoUiState.Loading)
    val uiState: StateFlow<ResumenPartidoUiState> = _uiState.asStateFlow()
    private val _mensajes = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val mensajes: SharedFlow<String> = _mensajes.asSharedFlow()
    private var variacionResumen = 0
    private var resumenGuardado: ResumenPartido? = null

    fun cargar(partidoId: Long) {
        viewModelScope.launch {
            _uiState.value = ResumenPartidoUiState.Loading
            try {
                val partido = DesafioPartidoRepository.getPartidoConDetallesById(partidoId)
                    .getOrElse { throw it }
                val eventos = EventoPartidoRepository.getEventosPartido(partidoId)
                    .getOrElse { throw it }
                val estado = crearEstado(partido, eventos)

                // Si ya hay un resumen guardado se muestra sin volver a consultar a la IA.
                resumenGuardado = ResumenPartidoRepository.getResumen(partidoId).getOrNull()
                val guardado = resumenGuardado
                if (guardado != null) {
                    _uiState.value = estado.conResumen(guardado)
                    return@launch
                }

                // Si la IA no responde se muestra el resumen local de respaldo, sin guardarlo.
                val resumenIa = ResumenPartidoGenerator.generar(estado.partido, eventos)
                if (resumenIa == null) {
                    _uiState.value = estado
                    return@launch
                }
                val texto = formatearResumenIa(resumenIa)
                resumenGuardado = ResumenPartidoRepository.guardarGenerado(
                    partidoId = partidoId,
                    texto = texto,
                    generadoConIa = true,
                    usuarioId = usuarioId(),
                    anterior = null
                ).getOrNull()
                _uiState.value = resumenGuardado?.let { estado.conResumen(it) }
                    ?: estado.copy(resumen = texto)
            } catch (error: Exception) {
                Log.e("ResumenPartidoIaVM", "No se pudo cargar el resumen del partido $partidoId", error)
                _uiState.value = ResumenPartidoUiState.Error(
                    error.localizedMessage ?: "No se pudo cargar el resumen del partido."
                )
            }
        }
    }

    fun regenerarResumen(partidoId: Long) {
        val estado = _uiState.value as? ResumenPartidoUiState.Success ?: return
        if (estado.regeneracionesRestantes <= 0) {
            _mensajes.tryEmit("Ya se usaron las ${ResumenPartidoRepository.MAX_REGENERACIONES} regeneraciones de este partido")
            return
        }
        viewModelScope.launch {
            _uiState.value = ResumenPartidoUiState.Loading
            val resumenIa = ResumenPartidoGenerator.generar(estado.partido, estado.eventos)
            if (resumenIa == null) {
                _uiState.value = estado
                _mensajes.tryEmit("No se pudo generar el resumen con IA. Inténtalo de nuevo")
                return@launch
            }
            val texto = formatearResumenIa(resumenIa)
            val guardado = ResumenPartidoRepository.guardarGenerado(
                partidoId = partidoId,
                texto = texto,
                generadoConIa = true,
                usuarioId = usuarioId(),
                anterior = resumenGuardado
            ).getOrNull()
            if (guardado == null) {
                _uiState.value = estado
                _mensajes.tryEmit("No se pudo guardar el resumen")
                return@launch
            }
            resumenGuardado = guardado
            _uiState.value = estado.conResumen(guardado)
        }
    }

    fun aprobar(partidoId: Long, textoAprobado: String) {
        val estado = _uiState.value as? ResumenPartidoUiState.Success ?: return
        viewModelScope.launch {
            // El resumen de respaldo no se guarda al generarse: se registra recién al aprobarlo.
            val base = resumenGuardado ?: ResumenPartidoRepository.guardarGenerado(
                partidoId = partidoId,
                texto = estado.resumen,
                generadoConIa = false,
                usuarioId = usuarioId(),
                anterior = null
            ).getOrNull()
            val aprobado = base?.let {
                ResumenPartidoRepository.aprobar(it, textoAprobado, usuarioId()).getOrNull()
            }
            if (aprobado == null) {
                resumenGuardado = base
                _mensajes.tryEmit("No se pudo aprobar el resumen")
                return@launch
            }
            resumenGuardado = aprobado
            _uiState.value = estado.conResumen(aprobado)
            _mensajes.tryEmit("Resumen aprobado")
        }
    }

    private fun usuarioId(): String? = UserSessionManager.getCurrentUser()?.uid

    private fun ResumenPartidoUiState.Success.conResumen(guardado: ResumenPartido) = copy(
        resumen = guardado.textoAprobado ?: guardado.textoGenerado,
        aprobado = guardado.estaAprobado,
        regeneracionesRestantes =
            (ResumenPartidoRepository.MAX_REGENERACIONES - guardado.regeneraciones).coerceAtLeast(0)
    )

    // Separa los hechos con minuto de la interpretación general del partido.
    private fun formatearResumenIa(resumen: ResumenGenerado): String {
        val hechos = if (resumen.hechos.isEmpty()) {
            "No hay eventos registrados en la línea de tiempo del encuentro."
        } else {
            resumen.hechos.joinToString("\n") { "• ${it.minuto}' ${it.texto}" }
        }
        return "Hechos registrados\n$hechos\n\nInterpretación\n${resumen.interpretacion}"
    }

    private fun crearEstado(
        partido: PartidoConDetalles,
        eventos: List<EventoPartidoUI>
    ): ResumenPartidoUiState.Success {
        val goles = eventos.count { it.tipoEvento == TipoEvento.GOL }
        val marcadorLocal = if (goles > 0) {
            eventos.count { it.tipoEvento == TipoEvento.GOL && it.equipoId == partido.equipoLocalId }
        } else partido.golesLocal ?: 0
        val marcadorVisitante = if (goles > 0) {
            eventos.count { it.tipoEvento == TipoEvento.GOL && it.equipoId == partido.equipoVisitanteId }
        } else partido.golesVisitante ?: 0
        val jugadores = eventos
            .filter { it.tipoEvento == TipoEvento.GOL || it.tipoEvento == TipoEvento.ASISTENCIA }
            .mapNotNull { evento -> evento.jugadorNombre?.let { it to evento.tipoEvento } }
            .groupBy({ it.first }, { it.second })
            .map { (nombre, contribuciones) ->
                JugadorDestacado(
                    nombre = nombre,
                    goles = contribuciones.count { it == TipoEvento.GOL },
                    asistencias = contribuciones.count { it == TipoEvento.ASISTENCIA }
                )
            }
            .maxWithOrNull(compareBy<JugadorDestacado> { it.goles + it.asistencias }.thenBy { it.goles })

        val golesOrdenados = eventos
            .filter { it.tipoEvento == TipoEvento.GOL }
            .sortedBy { it.minuto }
        val resultado = when {
            marcadorLocal > marcadorVisitante -> "victoria de ${partido.equipoLocalNombre}"
            marcadorVisitante > marcadorLocal -> "victoria de ${partido.equipoVisitanteNombre}"
            else -> "empate"
        }
        val presentacion = if (variacionResumen % 2 == 0) {
            "El encuentro terminó con $resultado por ${marcadorLocal}-${marcadorVisitante}."
        } else {
            "Con un marcador de ${marcadorLocal}-${marcadorVisitante}, el partido cerró en $resultado."
        }
        val eventosGol = when {
            golesOrdenados.isEmpty() && marcadorLocal + marcadorVisitante == 0 ->
                "No hay goles registrados en la línea de tiempo del encuentro."
            golesOrdenados.isEmpty() ->
                "El marcador registra ${marcadorLocal + marcadorVisitante} goles, aunque no hay eventos individuales detallados."
            else ->
                "Los goles registrados llegaron ${golesOrdenados.joinToString { evento ->
                    "${evento.minuto}' (${evento.jugadorNombre ?: evento.equipoNombre})"
                }}."
        }
        val disciplina = eventos.count {
            it.tipoEvento == TipoEvento.TARJETA_AMARILLA || it.tipoEvento == TipoEvento.TARJETA_ROJA
        }
        val cierre = if (eventos.isEmpty()) {
            "El resumen se basa en el marcador disponible; todavía no hay eventos adicionales registrados."
        } else {
            val tiros = eventos.count { it.tipoEvento == TipoEvento.TIRO }
            val corners = eventos.count { it.tipoEvento == TipoEvento.CORNER }
            buildString {
                append("En el registro del partido aparecen $tiros tiros y $corners tiros de esquina")
                if (disciplina > 0) append(", además de $disciplina tarjetas")
                append(".")
            }
        }

        return ResumenPartidoUiState.Success(
            partido = partido.copy(golesLocal = marcadorLocal, golesVisitante = marcadorVisitante),
            eventos = eventos,
            resumen = "$presentacion\n\n$eventosGol\n\n$cierre",
            jugadorDestacado = jugadores
        )
    }
}

@Composable
fun ResumenPartidoIaScreen(
    navController: NavController,
    partidoId: Long,
    viewModel: ResumenPartidoIaViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var mostrarEditor by remember { mutableStateOf(false) }
    var textoEditado by remember { mutableStateOf("") }

    LaunchedEffect(partidoId) { viewModel.cargar(partidoId) }
    LaunchedEffect(Unit) {
        viewModel.mensajes.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        containerColor = DarkBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        when (val state = uiState) {
            ResumenPartidoUiState.Loading -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = PrimaryLime)
            }

            is ResumenPartidoUiState.Error -> Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(state.message, color = TextLight, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = { viewModel.cargar(partidoId) }) {
                    Text("Reintentar", color = PrimaryLime)
                }
            }

            is ResumenPartidoUiState.Success -> {
                var textoResumen by remember(state.resumen) { mutableStateOf(state.resumen) }
                var resumenAprobado by remember(state.resumen, state.aprobado) { mutableStateOf(state.aprobado) }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { navController.navigateUp() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = Color.White)
                        }
                        Column {
                            Text("Resumen con IA", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("Análisis inteligente del encuentro", color = TextMuted, fontSize = 12.sp)
                        }
                    }

                    MarcadorResumen(
                        equipoLocal = state.partido.equipoLocalNombre,
                        golesLocal = state.partido.golesLocal ?: 0,
                        equipoVisitante = state.partido.equipoVisitanteNombre,
                        golesVisitante = state.partido.golesVisitante ?: 0
                    )

                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkCardBackground),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, CardBorderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = Color(0xFF22320C), shape = RoundedCornerShape(7.dp)) {
                                    Text(
                                        "Análisis automático",
                                        color = PrimaryLime,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                                Text("Basado en eventos registrados", color = TextMuted, fontSize = 9.sp)
                            }
                            Text("Crónica del encuentro", color = PrimaryLime, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                textoResumen,
                                color = TextLight,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }

                    state.jugadorDestacado?.let { jugador ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DarkCardBackground),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, PrimaryLime),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(42.dp).background(Color(0xFF263B20), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        jugador.nombre.split(" ").take(2).mapNotNull { it.firstOrNull() }
                                            .joinToString("").uppercase(),
                                        color = PrimaryLime,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(jugador.nombre, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        buildList {
                                            if (jugador.goles > 0) add("${jugador.goles} goles")
                                            if (jugador.asistencias > 0) add("${jugador.asistencias} asistencias")
                                        }.joinToString(" • "),
                                        color = TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                Icon(Icons.Default.Star, contentDescription = "Jugador destacado", tint = PrimaryLime)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { viewModel.regenerarResumen(partidoId) },
                            enabled = state.regeneracionesRestantes > 0,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, CardBorderColor),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextLight),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Refresh, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Regenerar", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                textoEditado = textoResumen
                                mostrarEditor = true
                            },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, CardBorderColor),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextLight),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Edit, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Editar", fontSize = 12.sp)
                        }
                        Button(
                            onClick = { viewModel.aprobar(partidoId, textoResumen) },
                            modifier = Modifier.weight(1f),
                            enabled = !resumenAprobado,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryLime,
                                contentColor = DarkBackground,
                                disabledContainerColor = Color(0xFF40502C),
                                disabledContentColor = TextMuted
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                if (resumenAprobado) Icons.Default.Check else Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(if (resumenAprobado) "Aprobado" else "Aprobar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        "Regeneraciones disponibles: ${state.regeneracionesRestantes}",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(12.dp))

                    if (mostrarEditor) {
                        AlertDialog(
                            onDismissRequest = { mostrarEditor = false },
                            containerColor = DarkCardBackground,
                            title = { Text("Editar crónica", color = Color.White, fontWeight = FontWeight.Bold) },
                            text = {
                                TextField(
                                    value = textoEditado,
                                    onValueChange = { textoEditado = it },
                                    modifier = Modifier.fillMaxWidth().height(220.dp),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = InputBackgroundColor,
                                        unfocusedContainerColor = InputBackgroundColor,
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedIndicatorColor = PrimaryLime,
                                        unfocusedIndicatorColor = CardBorderColor
                                    )
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        if (textoEditado.isNotBlank()) textoResumen = textoEditado.trim()
                                        resumenAprobado = false
                                        mostrarEditor = false
                                    }
                                ) { Text("Guardar", color = PrimaryLime, fontWeight = FontWeight.Bold) }
                            },
                            dismissButton = {
                                TextButton(onClick = { mostrarEditor = false }) {
                                    Text("Cancelar", color = TextMuted)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarcadorResumen(
    equipoLocal: String,
    golesLocal: Int,
    equipoVisitante: String,
    golesVisitante: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DarkCardBackground, RoundedCornerShape(16.dp))
            .border(1.dp, CardBorderColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(equipoLocal, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(
            "$golesLocal - $golesVisitante",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Text(
            equipoVisitante,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
