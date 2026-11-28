package com.example.sportproapp.presentation.campeonatos

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.sportproapp.data.model.EstadoCampeonato
import com.example.sportproapp.data.model.formatearDiaMes
import com.example.sportproapp.data.model.formatearSoles
import com.example.sportproapp.data.model.inscripcionVencida
import com.example.sportproapp.presentation.auth.*
import com.example.sportproapp.presentation.mensualidades.AtrasadoRed
import com.example.sportproapp.presentation.mensualidades.BannerAviso
import com.example.sportproapp.presentation.mensualidades.FilaDato
import com.example.sportproapp.presentation.mensualidades.InfoBlue
import com.example.sportproapp.presentation.mensualidades.MensualidadHeader
import com.example.sportproapp.presentation.mensualidades.PagadoGreen
import com.example.sportproapp.presentation.mensualidades.PendienteYellow

// 10.10 Cierre y sorteo: solo el organizador, después del cierre de inscripción.
// El sorteo arma los cruces al azar y no se puede repetir.
@Composable
fun SorteoCampeonatoScreen(
    navController: NavController,
    campeonatoId: Long,
    viewModel: CampeonatoDetalleViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val procesando by viewModel.procesando.collectAsState()
    val mensaje by viewModel.mensaje.collectAsState()

    LaunchedEffect(campeonatoId) {
        viewModel.cargar(campeonatoId)
    }

    LaunchedEffect(mensaje) {
        mensaje?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.mensajeMostrado()
        }
    }

    Scaffold(containerColor = DarkBackground) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            when (val state = uiState) {
                is CampeonatoDetalleUiState.Loading -> {
                    MensualidadHeader(titulo = "Iniciar campeonato", onBack = { navController.popBackStack() })
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = PrimaryLime)
                    }
                }

                is CampeonatoDetalleUiState.Error -> {
                    MensualidadHeader(titulo = "Iniciar campeonato", onBack = { navController.popBackStack() })
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = state.message, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                    }
                }

                is CampeonatoDetalleUiState.Success -> {
                    val detalle = state.detalle
                    val campeonato = detalle.campeonato
                    val inscritos = detalle.clubes.size
                    val cupos = campeonato.cupos ?: 0
                    val conEquipo = detalle.clubes.filter { it.club.equipoCampeonatoId != null }
                    val sinEquipo = detalle.clubes.filter { it.club.equipoCampeonatoId == null }
                    val recaudado = detalle.clubes.sumOf { it.club.montoPagado }
                    val esOrganizador = viewModel.esAdministrador &&
                            campeonato.academiaOrganizadoraId == viewModel.miAcademiaId
                    val puedeSortear = esOrganizador &&
                            campeonato.estado == EstadoCampeonato.INSCRIPCION &&
                            campeonato.inscripcionVencida() &&
                            inscritos >= 2

                    MensualidadHeader(
                        titulo = "Iniciar campeonato",
                        subtitulo = "Inscripción cerrada el ${formatearDiaMes(campeonato.fechaCierreInscripcion)}",
                        onBack = { navController.popBackStack() }
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Spacer(modifier = Modifier.height(2.dp))

                        TarjetaCampeonato {
                            FilaDato("Clubes inscritos", "$inscritos / $cupos")
                            FilaDato("Con equipo confirmado", conEquipo.size.toString(), PagadoGreen)
                            FilaDato(
                                "Sin equipo confirmado",
                                if (sinEquipo.isEmpty()) "0" else "${sinEquipo.size} · ${sinEquipo.joinToString { it.nombre }}",
                                if (sinEquipo.isEmpty()) TextMuted else AtrasadoRed
                            )
                            SeparadorCampeonato()
                            FilaDato("Recaudado (simulado)", formatearSoles(recaudado), PrimaryLime)
                            FilaDato("Premio", formatearSoles(campeonato.premio ?: 0.0), PendienteYellow)
                        }

                        if (sinEquipo.isNotEmpty()) {
                            BannerAviso(
                                icon = Icons.Default.Warning,
                                texto = "${sinEquipo.joinToString { it.nombre }} no confirmó su equipo: su rival gana por W.O. " +
                                        "y pierde el pago de inscripción.",
                                color = AtrasadoRed
                            )
                        }

                        if (inscritos < cupos) {
                            BannerAviso(
                                icon = Icons.Outlined.Info,
                                texto = "Hay menos clubes que cupos: el club que quede sin rival pasa directo a la siguiente ronda.",
                                color = InfoBlue
                            )
                        }

                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .background(PrimaryLime.copy(alpha = 0.12f), CircleShape)
                                    .border(1.dp, PrimaryLime.copy(alpha = 0.5f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Shuffle, contentDescription = null, tint = PrimaryLime, modifier = Modifier.size(28.dp))
                            }
                        }

                        Text(
                            text = "El sorteo arma los cruces al azar y queda registrado: no se puede repetir ni cambiar.",
                            color = TextMuted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        BotonCampeonato(
                            texto = "Sortear llaves e iniciar",
                            icono = Icons.Default.Shuffle,
                            habilitado = puedeSortear,
                            cargando = procesando,
                            onClick = {
                                // Al terminar vuelve al campeonato, que ya muestra las llaves
                                viewModel.sortear { navController.popBackStack() }
                            }
                        )

                        if (!puedeSortear) {
                            Text(
                                text = when {
                                    !esOrganizador -> "Solo el organizador puede sortear."
                                    campeonato.estado != EstadoCampeonato.INSCRIPCION -> "El sorteo de este campeonato ya se realizó."
                                    inscritos < 2 -> "Se necesitan al menos 2 clubes inscritos para sortear."
                                    else -> "El sorteo se habilita al cierre de la inscripción."
                                },
                                color = TextMuted,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}
