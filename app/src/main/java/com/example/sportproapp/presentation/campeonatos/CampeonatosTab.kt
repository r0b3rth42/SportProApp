package com.example.sportproapp.presentation.campeonatos

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.sportproapp.data.model.CampeonatoResumen
import com.example.sportproapp.data.model.EstadoCampeonato
import com.example.sportproapp.data.model.formatearDiaMes
import com.example.sportproapp.data.model.formatearSoles
import com.example.sportproapp.data.model.inscripcionVencida
import com.example.sportproapp.presentation.auth.*

private val FILTROS = listOf("Inscripción", "En curso", "Finalizados", "Míos")

// 10.01 Campeonatos: contenido de la tercera pestaña de Partidos
@Composable
fun CampeonatosTab(
    navController: NavController,
    viewModel: CampeonatosViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var filtro by rememberSaveable { mutableIntStateOf(0) }

    // Recargar al entrar y al volver del detalle
    LaunchedEffect(Unit) {
        viewModel.cargarCampeonatos()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FILTROS.forEachIndexed { indice, texto ->
                ChipCampeonato(texto = texto, seleccionado = filtro == indice) { filtro = indice }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (val state = uiState) {
            is CampeonatosUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryLime)
                }
            }

            is CampeonatosUiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = state.message, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                }
            }

            is CampeonatosUiState.Success -> {
                val campeonatos = state.campeonatos.filter { resumen ->
                    when (filtro) {
                        0 -> resumen.campeonato.estado == EstadoCampeonato.INSCRIPCION
                        1 -> resumen.campeonato.estado == EstadoCampeonato.EN_CURSO
                        2 -> resumen.campeonato.estado == EstadoCampeonato.FINALIZADO ||
                                resumen.campeonato.estado == EstadoCampeonato.CANCELADO
                        else -> resumen.soyOrganizador || resumen.miClubInscrito
                    }
                }

                if (campeonatos.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (filtro) {
                                0 -> "No hay campeonatos con inscripción abierta."
                                1 -> "No hay campeonatos en curso."
                                2 -> "Aún no hay campeonatos finalizados."
                                else -> "Tu club no organiza ni está inscrito en ningún campeonato."
                            },
                            color = TextMuted,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(campeonatos) { resumen ->
                            ItemCampeonato(
                                resumen = resumen,
                                onClick = { navController.navigate("campeonato/${resumen.campeonato.id}") }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(90.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemCampeonato(resumen: CampeonatoResumen, onClick: () -> Unit) {
    val campeonato = resumen.campeonato
    val cupos = campeonato.cupos ?: 0
    val (textoInsignia, color) = insigniaCampeonato(campeonato, resumen.inscritos)
    val premio = formatearSoles(campeonato.premio ?: 0.0)

    TarjetaCampeonato(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InsigniaCampeonato(textoInsignia, color)
                if (resumen.soyOrganizador) {
                    InsigniaCampeonato("ORGANIZAS", PrimaryLime)
                } else if (resumen.miClubInscrito) {
                    InsigniaCampeonato("INSCRITO", PrimaryLime)
                }
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(text = campeonato.nombre, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    text = "Organiza ${resumen.organizadorNombre} · premio $premio",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
        }

        when (campeonato.estado) {
            EstadoCampeonato.INSCRIPCION -> {
                BarraCupos(resumen.inscritos, cupos)
                Text(
                    text = "${resumen.inscritos} de $cupos clubes · " +
                            (if (campeonato.inscripcionVencida()) "inscripción cerrada el " else "inscripción hasta el ") +
                            "${formatearDiaMes(campeonato.fechaCierreInscripcion)} · " +
                            "${formatearSoles(campeonato.montoInscripcion ?: 0.0)} por club",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            EstadoCampeonato.EN_CURSO -> {
                Text(
                    text = "${resumen.inscritos} clubes · ver llaves, partidos y equipos",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            EstadoCampeonato.FINALIZADO -> {
                Text(
                    text = "Campeón: ${resumen.campeonNombre ?: "sin definir"}",
                    color = PrimaryLime,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            else -> {
                Text(text = "El organizador canceló el campeonato.", color = TextMuted, fontSize = 11.sp)
            }
        }
    }
}
