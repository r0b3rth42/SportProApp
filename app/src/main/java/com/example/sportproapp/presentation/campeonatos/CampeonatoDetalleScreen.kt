package com.example.sportproapp.presentation.campeonatos

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.sportproapp.data.model.AppPermission
import com.example.sportproapp.data.model.CUPOS_CAMPEONATO
import com.example.sportproapp.data.model.CampeonatoDetalle
import com.example.sportproapp.data.model.ClubInscritoUI
import com.example.sportproapp.data.model.EstadoCampeonato
import com.example.sportproapp.data.model.EstadoLlave
import com.example.sportproapp.data.model.MIN_JUGADORES_CAMPEONATO
import com.example.sportproapp.data.model.MetodoPago
import com.example.sportproapp.data.model.RelojCampeonato
import com.example.sportproapp.data.model.formatearCierre
import com.example.sportproapp.data.model.formatearDiaMes
import com.example.sportproapp.data.model.formatearFecha
import com.example.sportproapp.data.model.formatearSoles
import com.example.sportproapp.data.model.inscripcionVencida
import com.example.sportproapp.presentation.auth.*
import com.example.sportproapp.presentation.components.LocalUserSession
import com.example.sportproapp.presentation.components.RequirePermission
import com.example.sportproapp.presentation.mensualidades.OpcionMetodoPago
import com.example.sportproapp.presentation.mensualidades.iconoMetodo
import com.example.sportproapp.presentation.mensualidades.AtrasadoRed
import com.example.sportproapp.presentation.mensualidades.BannerAviso
import com.example.sportproapp.presentation.mensualidades.FilaDato
import com.example.sportproapp.presentation.mensualidades.InfoBlue
import com.example.sportproapp.presentation.mensualidades.MensualidadHeader
import com.example.sportproapp.presentation.mensualidades.PagadoGreen
import com.example.sportproapp.presentation.mensualidades.PendienteYellow
import kotlinx.coroutines.delay

// Pantalla del campeonato. Cambia según el estado y quién entra:
//   10.04 organizador · 10.07 otro club · 10.09 mi club inscrito (en inscripción)
//   10.11 a 10.13 en curso · 10.14 finalizado
@Composable
fun CampeonatoDetalleScreen(
    navController: NavController,
    campeonatoId: Long,
    viewModel: CampeonatoDetalleViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val procesando by viewModel.procesando.collectAsState()
    val mensaje by viewModel.mensaje.collectAsState()

    // Hora actual, para el cierre de inscripción y el reloj de los partidos
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Recargar al entrar y al volver del sorteo
    LaunchedEffect(campeonatoId) {
        viewModel.cargar(campeonatoId)
    }

    // Cada segundo avanza el reloj. Con partidos en juego se recarga el marcador cada 5 segundos,
    // y en cuanto un partido cumple su tiempo se recarga para cerrarlo.
    LaunchedEffect(campeonatoId) {
        var segundos = 0
        while (true) {
            delay(1000)
            ahora = System.currentTimeMillis()
            segundos++
            val detalle = (viewModel.uiState.value as? CampeonatoDetalleUiState.Success)?.detalle
            val enJuego = detalle?.llaves.orEmpty().filter { it.estado == EstadoLlave.EN_JUEGO }
            val algunoTermino = enJuego.any { RelojCampeonato.terminado(it.iniciadoEn, ahora) }
            if (algunoTermino || (enJuego.isNotEmpty() && segundos % 5 == 0)) {
                viewModel.cargar(campeonatoId, silencioso = true)
            }
        }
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
                    MensualidadHeader(titulo = "Campeonato", onBack = { navController.popBackStack() })
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = PrimaryLime)
                    }
                }

                is CampeonatoDetalleUiState.Error -> {
                    MensualidadHeader(titulo = "Campeonato", onBack = { navController.popBackStack() })
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = state.message, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                            TextButton(onClick = { viewModel.cargar(campeonatoId) }) {
                                Text("Reintentar", color = PrimaryLime)
                            }
                        }
                    }
                }

                is CampeonatoDetalleUiState.Success -> {
                    val detalle = state.detalle
                    val campeonato = detalle.campeonato
                    val miAcademiaId = viewModel.miAcademiaId
                    val miClub = detalle.clubes.firstOrNull { it.club.academiaId == miAcademiaId }
                    val soyOrganizador = viewModel.esAdministrador && campeonato.academiaOrganizadoraId == miAcademiaId

                    MensualidadHeader(
                        titulo = campeonato.nombre,
                        subtitulo = when (campeonato.estado) {
                            EstadoCampeonato.INSCRIPCION -> when {
                                soyOrganizador -> "Eres el organizador"
                                miClub != null -> "Tu club: ${miClub.nombre}"
                                else -> "Organiza ${detalle.organizadorNombre}"
                            }
                            EstadoCampeonato.EN_CURSO -> {
                                val fase = detalle.fases.firstOrNull { it.estado != "FINALIZADA" }
                                "En curso · ${fase?.nombre?.lowercase() ?: "llaves"}"
                            }
                            EstadoCampeonato.FINALIZADO -> "Finalizado · ${formatearFecha(campeonato.fechaFin)}"
                            else -> "Cancelado"
                        },
                        onBack = { navController.popBackStack() }
                    )

                    when (campeonato.estado) {
                        EstadoCampeonato.INSCRIPCION -> when {
                            soyOrganizador -> OrganizadorInscripcion(
                                detalle = detalle,
                                ahora = ahora,
                                procesando = procesando,
                                onFormarEquipo = { navController.navigate("campeonato-equipo/$campeonatoId") },
                                onSortear = { navController.navigate("campeonato-sorteo/$campeonatoId") },
                                onModificarCupos = { cupos, alGuardar -> viewModel.modificarCupos(cupos, alGuardar) },
                                onCancelar = { viewModel.cancelar { navController.popBackStack() } }
                            )

                            miClub != null -> MiClubInscrito(
                                detalle = detalle,
                                miClub = miClub,
                                ahora = ahora,
                                onFormarEquipo = { navController.navigate("campeonato-equipo/$campeonatoId") }
                            )

                            else -> OtroClubInscripcion(
                                detalle = detalle,
                                ahora = ahora,
                                esAdministrador = viewModel.esAdministrador && !miAcademiaId.isNullOrEmpty(),
                                miClubNombre = viewModel.miClubNombre.collectAsState().value,
                                procesando = procesando,
                                onInscribir = { metodo, alInscribir -> viewModel.inscribirMiClub(metodo, alInscribir) }
                            )
                        }

                        EstadoCampeonato.EN_CURSO, EstadoCampeonato.FINALIZADO -> CampeonatoEnCurso(
                            navController = navController,
                            detalle = detalle,
                            ahora = ahora,
                            soyOrganizador = soyOrganizador,
                            procesando = procesando,
                            viewModel = viewModel
                        )

                        else -> CampeonatoCancelado(detalle)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------
// 10.04 Organizador · inscripción abierta (con 10.05 Modificar número de clubes)
// ---------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrganizadorInscripcion(
    detalle: CampeonatoDetalle,
    ahora: Long,
    procesando: Boolean,
    onFormarEquipo: () -> Unit,
    onSortear: () -> Unit,
    onModificarCupos: (Int, () -> Unit) -> Unit,
    onCancelar: () -> Unit
) {
    val campeonato = detalle.campeonato
    val inscritos = detalle.clubes.size
    val vencida = campeonato.inscripcionVencida(ahora)
    val recaudado = detalle.clubes.sumOf { it.club.montoPagado }

    // El club organizador también juega: forma su equipo como los demás
    val miClub = detalle.clubes.firstOrNull { it.club.academiaId == campeonato.academiaOrganizadoraId }

    var mostrarCupos by remember { mutableStateOf(false) }
    var mostrarCancelar by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(2.dp))

        TarjetaCupos(
            campeonato = campeonato,
            inscritos = inscritos,
            organizador = detalle.organizadorNombre,
            detalle = if (vencida) {
                "Inscripción cerrada el ${formatearCierre(campeonato.fechaCierreInscripcion)}"
            } else {
                "Inscripción hasta el ${formatearCierre(campeonato.fechaCierreInscripcion)}"
            }
        )

        TarjetaCampeonato {
            FilaDato("Inscripción por club", formatearSoles(campeonato.montoInscripcion ?: 0.0))
            FilaDato("Recaudado (simulado)", formatearSoles(recaudado), PrimaryLime)
            FilaDato("Premio", formatearSoles(campeonato.premio ?: 0.0), PendienteYellow)
        }

        EtiquetaSeccion("Clubes inscritos ($inscritos) · sin jugadores hasta el inicio")
        TarjetaClubes(
            clubes = detalle.clubes,
            organizadorId = campeonato.academiaOrganizadoraId,
            miAcademiaId = null,
            mostrarEstadoEquipo = true
        )

        // «Sortear» se habilita al vencer el plazo, aunque no se llenen los cupos
        BotonCampeonato(
            texto = if (vencida) "Sortear" else "Sortear · se habilita al cierre (${formatearDiaMes(campeonato.fechaCierreInscripcion)})",
            icono = if (vencida) Icons.Default.Shuffle else Icons.Default.Lock,
            habilitado = vencida,
            onClick = onSortear
        )

        if (!vencida && miClub != null) {
            BotonSecundarioCampeonato(
                texto = if (miClub.jugadoresPlantel == 0) "Formar equipo de mi club" else "Cambiar equipo de mi club (${miClub.jugadoresPlantel} jugadores)",
                icono = Icons.Default.Groups,
                onClick = onFormarEquipo
            )
        }

        if (!vencida) {
            BotonSecundarioCampeonato(
                texto = "Modificar número de clubes",
                icono = Icons.Default.Edit,
                onClick = { mostrarCupos = true }
            )
        }

        Text(
            text = "Cancelar campeonato",
            color = AtrasadoRed,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { mostrarCancelar = true }
                .padding(vertical = 8.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))
    }

    // 10.05 Modificar número de clubes
    if (mostrarCupos) {
        var cupos by remember { mutableIntStateOf(campeonato.cupos ?: 8) }
        ModalBottomSheet(
            onDismissRequest = { mostrarCupos = false },
            containerColor = DarkCardBackground
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Número de clubes", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CUPOS_CAMPEONATO.forEach { opcion ->
                        ChipCampeonato(
                            texto = opcion.toString(),
                            seleccionado = cupos == opcion,
                            bloqueado = opcion < inscritos
                        ) { cupos = opcion }
                    }
                }
                Text(
                    text = "No puede ser menor a los $inscritos clubes ya inscritos. Se avisa a los clubes inscritos del cambio.",
                    color = TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                BotonCampeonato(
                    texto = "Guardar",
                    icono = Icons.Default.Check,
                    cargando = procesando,
                    onClick = { onModificarCupos(cupos) { mostrarCupos = false } }
                )
            }
        }
    }

    if (mostrarCancelar) {
        AlertDialog(
            onDismissRequest = { mostrarCancelar = false },
            containerColor = DarkCardBackground,
            title = { Text("Cancelar campeonato", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
            text = {
                Text(
                    "Se avisará a los clubes inscritos. Esta acción no se puede deshacer.",
                    color = TextLight,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    mostrarCancelar = false
                    onCancelar()
                }) {
                    Text("Cancelar campeonato", color = AtrasadoRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarCancelar = false }) {
                    Text("Volver", color = TextMuted)
                }
            }
        )
    }
}

// ---------------------------------------------------------------------
// 10.07 Otro club · inscripción abierta (con 10.08 Inscribir mi club)
// ---------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OtroClubInscripcion(
    detalle: CampeonatoDetalle,
    ahora: Long,
    esAdministrador: Boolean,
    miClubNombre: String,
    procesando: Boolean,
    onInscribir: (MetodoPago, () -> Unit) -> Unit
) {
    val campeonato = detalle.campeonato
    val inscritos = detalle.clubes.size
    val cupos = campeonato.cupos ?: 0
    val vencida = campeonato.inscripcionVencida(ahora)
    val hayCupos = inscritos < cupos
    val monto = formatearSoles(campeonato.montoInscripcion ?: 0.0)

    var mostrarInscripcion by remember { mutableStateOf(false) }
    var metodoPago by remember { mutableStateOf(MetodoPago.YAPE_PLIN) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(2.dp))

        TarjetaCupos(
            campeonato = campeonato,
            inscritos = inscritos,
            organizador = detalle.organizadorNombre,
            detalle = when {
                vencida -> "Inscripción cerrada el ${formatearCierre(campeonato.fechaCierreInscripcion)}"
                hayCupos -> "Inscripción hasta el ${formatearCierre(campeonato.fechaCierreInscripcion)} · quedan ${cupos - inscritos} cupos"
                else -> "Inscripción hasta el ${formatearCierre(campeonato.fechaCierreInscripcion)} · sin cupos"
            }
        )

        DatosCampeonato(detalle)

        EtiquetaSeccion("Clubes inscritos ($inscritos)")
        TarjetaClubes(
            clubes = detalle.clubes,
            organizadorId = campeonato.academiaOrganizadoraId,
            miAcademiaId = null,
            mostrarEstadoEquipo = false
        )

        Text(
            text = "Los jugadores de cada club se verán cuando empiece el campeonato.",
            color = TextMuted,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )

        when {
            vencida -> Text("La inscripción ya cerró. A la espera del sorteo.", color = TextMuted, fontSize = 13.sp)
            !hayCupos -> Text("Ya no quedan cupos en este campeonato.", color = TextMuted, fontSize = 13.sp)
            !esAdministrador -> Text("Solo el administrador de tu club puede inscribirlo.", color = TextMuted, fontSize = 13.sp)
            else -> BotonCampeonato(
                texto = "Inscribir mi club",
                icono = Icons.Default.Check,
                onClick = { mostrarInscripcion = true }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    // 10.08 Inscribir mi club: se inscribe el club y se paga (simulado)
    if (mostrarInscripcion) {
        ModalBottomSheet(
            onDismissRequest = { mostrarInscripcion = false },
            containerColor = DarkCardBackground
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Inscribir $miClubNombre", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    text = "Se inscribe el club. Después formas el equipo del campeonato con jugadores de tu club.",
                    color = TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                TarjetaCampeonato(colorBorde = CardBorderColor) {
                    FilaDato("Inscripción", monto, PendienteYellow)
                    FilaDato("Equipo confirmado hasta", formatearCierre(campeonato.fechaCierreInscripcion))
                }
                // Mismos métodos de pago simulado que en mensualidades (4.03)
                Text(text = "ELIGE CÓMO PAGAR", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                MetodoPago.entries.forEach { metodo ->
                    OpcionMetodoPago(
                        metodo = metodo,
                        icon = iconoMetodo(metodo),
                        seleccionado = metodo == metodoPago,
                        onClick = { metodoPago = metodo }
                    )
                }
                BannerAviso(
                    icon = Icons.Default.Warning,
                    texto = "Si al cierre no has formado un equipo con $MIN_JUGADORES_CAMPEONATO jugadores o más, pierdes tu partido por W.O. y el pago de inscripción.",
                    color = PendienteYellow
                )
                BotonCampeonato(
                    texto = "Pagar $monto e inscribirme",
                    icono = Icons.Default.Check,
                    cargando = procesando,
                    onClick = { onInscribir(metodoPago) { mostrarInscripcion = false } }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------
// 10.09 Mi club inscrito
// ---------------------------------------------------------------------
@Composable
private fun MiClubInscrito(
    detalle: CampeonatoDetalle,
    miClub: ClubInscritoUI,
    ahora: Long,
    onFormarEquipo: () -> Unit
) {
    val campeonato = detalle.campeonato
    val inscritos = detalle.clubes.size
    val vencida = campeonato.inscripcionVencida(ahora)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(2.dp))

        TarjetaCampeonato {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                InsigniaCampeonato("INSCRITO", PagadoGreen)
                Text(text = "$inscritos / ${campeonato.cupos ?: 0} clubes", color = TextMuted, fontSize = 11.sp)
            }
            FilaDato(
                "Pago de inscripción",
                if (miClub.club.numeroOperacion != null) {
                    "${formatearSoles(miClub.club.montoPagado)} · ${miClub.club.numeroOperacion}"
                } else {
                    "Sin costo (organizador)"
                }
            )
            FilaDato("Cierre de inscripción", formatearCierre(campeonato.fechaCierreInscripcion))
        }

        TarjetaMiEquipo(miClub)

        if (vencida) {
            Text("La inscripción ya cerró. A la espera del sorteo.", color = TextMuted, fontSize = 13.sp)
        } else {
            RequirePermission(permission = AppPermission.GESTIONAR_EQUIPOS, userSession = LocalUserSession.current) {
                BotonCampeonato(
                    texto = if (miClub.jugadoresPlantel == 0) "Formar equipo del campeonato" else "Cambiar jugadores del equipo",
                    icono = Icons.Default.Groups,
                    onClick = onFormarEquipo
                )
                Text(
                    text = "Elige $MIN_JUGADORES_CAMPEONATO jugadores o más de tu club que califiquen " +
                            "para ${campeonato.categoria ?: "la categoría"}.",
                    color = TextMuted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        EtiquetaSeccion("Clubes inscritos ($inscritos)")
        TarjetaClubes(
            clubes = detalle.clubes,
            organizadorId = campeonato.academiaOrganizadoraId,
            miAcademiaId = miClub.club.academiaId,
            mostrarEstadoEquipo = false
        )

        Spacer(modifier = Modifier.height(16.dp))
    }

}

// Estado del equipo de mi club: confirmado, con pocos jugadores o sin formar
@Composable
private fun TarjetaMiEquipo(miClub: ClubInscritoUI) {
    val (color, titulo, texto) = when {
        miClub.equipoConfirmado -> Triple(
            PagadoGreen,
            "Equipo del campeonato: confirmado",
            "${miClub.jugadoresPlantel} jugadores"
        )
        miClub.jugadoresPlantel > 0 -> Triple(
            PendienteYellow,
            "Equipo con menos de $MIN_JUGADORES_CAMPEONATO jugadores",
            "${miClub.jugadoresPlantel} jugadores. Complétalo o pierdes por W.O. y el pago."
        )
        else -> Triple(
            PendienteYellow,
            "Equipo del campeonato: sin formar",
            "Fórmalo antes del cierre o pierdes por W.O. y el pago."
        )
    }
    TarjetaCampeonato(colorBorde = color.copy(alpha = 0.6f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (miClub.equipoConfirmado) Icons.Outlined.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(titulo, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(texto, color = TextMuted, fontSize = 11.sp)
            }
        }
    }
}

// Datos generales del campeonato (10.07 y campeonato cancelado)
@Composable
private fun DatosCampeonato(detalle: CampeonatoDetalle) {
    val campeonato = detalle.campeonato
    TarjetaCampeonato {
        FilaDato("Categoría", textoCategoria(campeonato.categoria))
        FilaDato("Inscripción por club", formatearSoles(campeonato.montoInscripcion ?: 0.0))
        FilaDato("Premio", formatearSoles(campeonato.premio ?: 0.0), PendienteYellow)
        FilaDato("Sede", detalle.sedeNombre)
        if (!campeonato.bases.isNullOrBlank()) {
            SeparadorCampeonato()
            Text(text = campeonato.bases, color = TextLight, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun CampeonatoCancelado(detalle: CampeonatoDetalle) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(2.dp))
        BannerAviso(
            icon = Icons.Default.Warning,
            texto = "El organizador canceló este campeonato antes del sorteo.",
            color = AtrasadoRed
        )
        DatosCampeonato(detalle)
        EtiquetaSeccion("Clubes que se habían inscrito (${detalle.clubes.size})")
        TarjetaClubes(
            clubes = detalle.clubes,
            organizadorId = detalle.campeonato.academiaOrganizadoraId,
            miAcademiaId = null,
            mostrarEstadoEquipo = false
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}
