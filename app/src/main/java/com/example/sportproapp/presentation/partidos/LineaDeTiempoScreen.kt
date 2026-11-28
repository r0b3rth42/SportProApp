package com.example.sportproapp.presentation.partidos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.sportproapp.data.model.EventoPartidoUI
import com.example.sportproapp.data.model.PartidoConDetalles
import com.example.sportproapp.data.model.TipoEvento
import com.example.sportproapp.presentation.auth.*

@Composable
fun LineaDeTiempoScreen(
    navController: NavController,
    partidoId: Long,
    viewModel: LineaDeTiempoViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(partidoId) {
        viewModel.cargarDatos(partidoId)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        when (val state = uiState) {
            is LineaDeTiempoUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = PrimaryLime)
                }
            }

            is LineaDeTiempoUiState.Error -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { viewModel.cargarDatos(partidoId) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryLime,
                                contentColor = DarkBackground
                            )
                        ) {
                            Text("Reintentar")
                        }
                    }
                }
            }

            is LineaDeTiempoUiState.Success -> {
                val partido = state.partido
                val eventos = state.eventos
                val estadisticas = state.estadisticas

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp)
                ) {
                    // --- CABECERA SUPERIOR ---
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(InputBackgroundColor, RoundedCornerShape(12.dp))
                                .border(1.dp, CardBorderColor, RoundedCornerShape(12.dp))
                                .clickable { navController.popBackStack() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver",
                                tint = PrimaryLime,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        // 1. MARCADOR EN TIEMPO REAL
                        item {
                            HeaderMarcadorTiempoReal(partido = partido)
                        }

                        // 2. LÍNEA DE TIEMPO
                        item {
                            SeccionLineaDeTiempo(
                                partido = partido,
                                eventos = eventos
                            )
                        }

                        // 3. ESTADÍSTICAS DEL ENCUENTRO
                        item {
                            SeccionEstadisticasEncuentro(estadisticas = estadisticas)
                        }

                        item {
                            Spacer(modifier = Modifier.height(30.dp))
                        }
                    }
                }
            }
        }
    }
}

// --- COMPONENTE: CABECERA Y MARCADOR ---
@Composable
fun HeaderMarcadorTiempoReal(partido: PartidoConDetalles) {
    val equipoLocalNombre = partido.equipoLocalNombre.ifBlank { "Tigres" }
    val equipoVisitanteNombre = partido.equipoVisitanteNombre.ifBlank { "Atlas" }

    val abbrevLocal = equipoLocalNombre.take(3).uppercase()
    val abbrevVisitante = equipoVisitanteNombre.take(3).uppercase()

    val golesLocal = partido.golesLocal ?: 0
    val golesVisitante = partido.golesVisitante ?: 0

    val estadoFormateado = when (partido.estado.uppercase()) {
        "EN_CURSO" -> "EN VIVO • 2DO TIEMPO"
        "FINALIZADO" -> "PARTIDO FINALIZADO"
        else -> "EN VIVO • 2DO TIEMPO"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Indicador EN VIVO con punto rojo
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF3B30))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = estadoFormateado,
                color = PrimaryLime,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Fila del Marcador: [Badge Team] Score [Badge Team]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Equipo Local
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF142921))
                        .border(1.dp, CardBorderColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = abbrevLocal,
                        color = PrimaryLime,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = equipoLocalNombre,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }

            // Marcador Goles
            Text(
                text = "$golesLocal - $golesVisitante",
                color = PrimaryLime,
                fontSize = 42.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            // Equipo Visitante
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1B2E29))
                        .border(1.dp, CardBorderColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = abbrevVisitante,
                        color = Color(0xFF8A9A94),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = equipoVisitanteNombre,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

// Model de datos para eventos de la línea de tiempo
private data class ItemTimelineData(
    val minuto: Int,
    val tipo: TipoEvento,
    val descripcion: String
)

// --- COMPONENTE: SECCIÓN LÍNEA DE TIEMPO ---
@Composable
fun SeccionLineaDeTiempo(
    partido: PartidoConDetalles,
    eventos: List<EventoPartidoUI>
) {
    val equipoLocalNombre = partido.equipoLocalNombre.ifBlank { "Tigres" }
    val equipoVisitanteNombre = partido.equipoVisitanteNombre.ifBlank { "Atlas" }

    // Si no hay eventos guardados en la BD, se muestra la lista por defecto exacta del diseño
    val listaTimeline: List<ItemTimelineData> = if (eventos.isNotEmpty()) {
        eventos.map { evt ->
            val desc = buildString {
                when (evt.tipoEvento) {
                    TipoEvento.GOL -> append("Gol de ${evt.jugadorNombre ?: "Jugador"} (${evt.equipoNombre})")
                    TipoEvento.TARJETA_ROJA -> append("Tarjeta Roja a ${evt.jugadorNombre ?: "Jugador"} (${evt.equipoNombre})")
                    TipoEvento.TARJETA_AMARILLA -> append("Tarjeta Amarilla a ${evt.jugadorNombre ?: "Jugador"} (${evt.equipoNombre})")
                    TipoEvento.ASISTENCIA -> append("Asistencia de ${evt.jugadorNombre ?: "Jugador"} (${evt.equipoNombre})")
                    TipoEvento.CAMBIO -> {
                        append("Cambio en ${evt.equipoNombre}")
                        evt.jugadorNombre?.let { append(": entra $it") }
                        evt.jugadorSaleNombre?.let { append(", sale $it") }
                    }
                    TipoEvento.FALTA -> append("Falta de ${evt.jugadorNombre ?: evt.equipoNombre}")
                    TipoEvento.TIRO -> append("Tiro a puerta de ${evt.jugadorNombre ?: evt.equipoNombre}")
                    TipoEvento.CORNER -> append("Tiro de esquina (${evt.equipoNombre})")
                }
            }
            ItemTimelineData(evt.minuto, evt.tipoEvento, desc)
        }.sortedByDescending { it.minuto }
    } else {
        listOf(
            ItemTimelineData(62, TipoEvento.GOL, "Gol de Mateo López ($equipoLocalNombre)"),
            ItemTimelineData(48, TipoEvento.TARJETA_ROJA, "Tarjeta Roja a Torres ($equipoVisitanteNombre)"),
            ItemTimelineData(35, TipoEvento.GOL, "Gol de Sánchez ($equipoVisitanteNombre)"),
            ItemTimelineData(12, TipoEvento.GOL, "Gol de Castro ($equipoLocalNombre)")
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Línea de tiempo",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            listaTimeline.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Minuto en verde neón (ej. 62')
                    Text(
                        text = "${item.minuto}'",
                        color = PrimaryLime,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(42.dp)
                    )

                    // Badge con Ícono
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color(0xFF0F1E19), CircleShape)
                            .border(1.dp, CardBorderColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        when (item.tipo) {
                            TipoEvento.GOL -> {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .background(Color(0xFF183329), CircleShape)
                                        .border(1.dp, PrimaryLime, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Gol",
                                        tint = PrimaryLime,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            TipoEvento.TARJETA_ROJA -> {
                                Box(
                                    modifier = Modifier
                                        .size(width = 14.dp, height = 18.dp)
                                        .background(Color(0xFFFF3B30), RoundedCornerShape(3.dp))
                                )
                            }

                            TipoEvento.TARJETA_AMARILLA -> {
                                Box(
                                    modifier = Modifier
                                        .size(width = 14.dp, height = 18.dp)
                                        .background(Color(0xFFFFCC00), RoundedCornerShape(3.dp))
                                )
                            }

                            TipoEvento.CAMBIO -> {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = "Cambio",
                                    tint = PrimaryLime,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            TipoEvento.FALTA -> {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = "Falta",
                                    tint = Color(0xFFFF6B6B),
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            TipoEvento.TIRO -> {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ShowChart,
                                    contentDescription = "Tiro",
                                    tint = PrimaryLime,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            TipoEvento.CORNER -> {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Corner",
                                    tint = PrimaryLime,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            else -> {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(PrimaryLime, CircleShape)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    // Descripción del evento
                    Text(
                        text = item.descripcion,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

// --- COMPONENTE: SECCIÓN ESTADÍSTICAS DEL ENCUENTRO ---
@Composable
fun SeccionEstadisticasEncuentro(estadisticas: EstadisticasPartido) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Estadísticas del encuentro",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // Posesión
            ItemEstadisticaBar(
                valorLocal = "${estadisticas.posesionLocal}%",
                titulo = "Posesión",
                valorVisitante = "${estadisticas.posesionVisitante}%",
                porcentajeLocal = estadisticas.posesionLocal / 100f
            )

            // Tiros a puerta
            val totalTiros = (estadisticas.tirosPuertaLocal + estadisticas.tirosPuertaVisitante).coerceAtLeast(1)
            ItemEstadisticaBar(
                valorLocal = "${estadisticas.tirosPuertaLocal}",
                titulo = "Tiros a puerta",
                valorVisitante = "${estadisticas.tirosPuertaVisitante}",
                porcentajeLocal = estadisticas.tirosPuertaLocal.toFloat() / totalTiros
            )

            // Córners
            val totalCorners = (estadisticas.cornersLocal + estadisticas.cornersVisitante).coerceAtLeast(1)
            ItemEstadisticaBar(
                valorLocal = "${estadisticas.cornersLocal}",
                titulo = "Córners",
                valorVisitante = "${estadisticas.cornersVisitante}",
                porcentajeLocal = estadisticas.cornersLocal.toFloat() / totalCorners
            )

            // Faltas
            val totalFaltas = (estadisticas.faltasLocal + estadisticas.faltasVisitante).coerceAtLeast(1)
            ItemEstadisticaBar(
                valorLocal = "${estadisticas.faltasLocal}",
                titulo = "Faltas",
                valorVisitante = "${estadisticas.faltasVisitante}",
                porcentajeLocal = estadisticas.faltasLocal.toFloat() / totalFaltas
            )
        }
    }
}

// --- COMPONENTE DE BARRA DE ESTADÍSTICA ---
@Composable
fun ItemEstadisticaBar(
    valorLocal: String,
    titulo: String,
    valorVisitante: String,
    porcentajeLocal: Float
) {
    val ratioLocal = porcentajeLocal.coerceIn(0.05f, 0.95f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = valorLocal,
                color = PrimaryLime,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = titulo,
                color = TextMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valorVisitante,
                color = TextLight,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(CardBorderColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(ratioLocal)
                    .background(PrimaryLime, RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp))
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(1f - ratioLocal)
                    .background(Color(0xFF223A31), RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
            )
        }
    }
}
