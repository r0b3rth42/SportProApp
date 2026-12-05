package com.example.sportproapp.presentation.campeonatos

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.sportproapp.data.model.JugadorCandidato
import com.example.sportproapp.data.model.MIN_JUGADORES_CAMPEONATO
import com.example.sportproapp.data.model.formatearCierre
import com.example.sportproapp.presentation.auth.*
import com.example.sportproapp.presentation.mensualidades.BannerAviso
import com.example.sportproapp.presentation.mensualidades.InfoBlue
import com.example.sportproapp.presentation.mensualidades.MensualidadHeader
import com.example.sportproapp.presentation.mensualidades.PagadoGreen
import com.example.sportproapp.presentation.mensualidades.PendienteYellow

// 10.15 Formar equipo del campeonato: el club elige, entre sus jugadores que califican
// para la categoría (tengan equipo o no), a los que lleva al campeonato. Se hace una vez
// para todo el campeonato y el jugador sigue en su equipo de siempre.
@Composable
fun FormarEquipoCampeonatoScreen(
    navController: NavController,
    campeonatoId: Long,
    viewModel: CampeonatoDetalleViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val candidatos by viewModel.candidatos.collectAsState()
    val procesando by viewModel.procesando.collectAsState()
    val mensaje by viewModel.mensaje.collectAsState()

    LaunchedEffect(campeonatoId) {
        viewModel.cargar(campeonatoId)
        viewModel.cargarCandidatos(campeonatoId)
    }

    LaunchedEffect(mensaje) {
        mensaje?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.mensajeMostrado()
        }
    }

    val campeonato = (uiState as? CampeonatoDetalleUiState.Success)?.detalle?.campeonato
    val lista = candidatos

    // Parte de los jugadores ya guardados
    var elegidos by remember(lista) {
        mutableStateOf(lista.orEmpty().filter { it.elegido }.map { it.jugador.perfil.id }.toSet())
    }

    Scaffold(containerColor = DarkBackground) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            MensualidadHeader(
                titulo = "Formar equipo",
                subtitulo = campeonato?.let { "${it.nombre} · ${textoCategoria(it.categoria)}" },
                onBack = { navController.popBackStack() }
            )

            when {
                lista == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryLime)
                }

                lista.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Tu club no tiene jugadores que califiquen para esta categoría.",
                        color = TextMuted,
                        fontSize = 14.sp
                    )
                }

                else -> {
                    val alcanza = elegidos.size >= MIN_JUGADORES_CAMPEONATO
                    val grupos = lista.groupBy { it.equipoNombre ?: "Sin equipo" }

                    TarjetaCampeonato(colorBorde = (if (alcanza) PagadoGreen else PendienteYellow).copy(alpha = 0.6f)) {
                        Text(
                            text = "${elegidos.size} jugadores elegidos · mínimo $MIN_JUGADORES_CAMPEONATO",
                            color = if (alcanza) PagadoGreen else PendienteYellow,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Elige entre los jugadores de tu club que califican. Siguen en su equipo de siempre.",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        grupos.forEach { (equipo, jugadores) ->
                            item(key = "grupo-$equipo") {
                                Spacer(modifier = Modifier.height(6.dp))
                                EtiquetaSeccion("$equipo (${jugadores.size})")
                            }
                            items(jugadores, key = { it.jugador.perfil.id }) { candidato ->
                                val id = candidato.jugador.perfil.id
                                FilaJugadorCandidato(
                                    candidato = candidato,
                                    marcado = id in elegidos,
                                    onCambiar = { elegidos = if (id in elegidos) elegidos - id else elegidos + id }
                                )
                            }
                        }
                        item(key = "aviso") {
                            Spacer(modifier = Modifier.height(8.dp))
                            BannerAviso(
                                icon = Icons.Outlined.Info,
                                texto = "Puedes cambiar los jugadores hasta el cierre de la inscripción" +
                                        (campeonato?.let { " (${formatearCierre(it.fechaCierreInscripcion)})" } ?: "") + ".",
                                color = InfoBlue
                            )
                        }
                    }

                    BotonCampeonato(
                        texto = "Guardar equipo (${elegidos.size} jugadores)",
                        icono = Icons.Default.Check,
                        habilitado = alcanza,
                        cargando = procesando,
                        onClick = { viewModel.guardarPlantel(elegidos.toList()) { navController.popBackStack() } }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun FilaJugadorCandidato(candidato: JugadorCandidato, marcado: Boolean, onCambiar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCambiar() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = marcado,
            onCheckedChange = { onCambiar() },
            colors = CheckboxDefaults.colors(
                checkedColor = PrimaryLime,
                uncheckedColor = CardBorderColor,
                checkmarkColor = DarkBackground
            )
        )
        Text(
            text = candidato.jugador.usuario.name,
            color = Color.White,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        if (candidato.jugador.perfil.posicion.isNotBlank()) {
            InsigniaCampeonato(candidato.jugador.perfil.posicion.uppercase(), TextMuted)
        }
    }
}
