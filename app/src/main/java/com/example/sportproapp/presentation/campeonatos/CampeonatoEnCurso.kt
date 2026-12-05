package com.example.sportproapp.presentation.campeonatos

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.sportproapp.data.model.CampeonatoDetalle
import com.example.sportproapp.data.model.CampeonatoLlave
import com.example.sportproapp.data.model.ClubInscritoUI
import com.example.sportproapp.data.model.DefinicionLlave
import com.example.sportproapp.data.model.EstadoCampeonato
import com.example.sportproapp.data.model.EstadoClubCampeonato
import com.example.sportproapp.data.model.EstadoLlave
import com.example.sportproapp.data.model.EtapaPartido
import com.example.sportproapp.data.model.RelojCampeonato
import com.example.sportproapp.data.model.formatearSoles
import com.example.sportproapp.presentation.auth.*
import com.example.sportproapp.presentation.mensualidades.AtrasadoRed
import com.example.sportproapp.presentation.mensualidades.BannerAviso
import com.example.sportproapp.presentation.mensualidades.FilaDato
import com.example.sportproapp.presentation.mensualidades.InfoBlue
import com.example.sportproapp.presentation.mensualidades.PendienteYellow

private val PESTANAS = listOf("Llaves", "Partidos", "Equipos")

// 10.11 Llaves · 10.12 Partidos · 10.13 Equipos · 10.14 Finalizado
@Composable
fun CampeonatoEnCurso(
    navController: NavController,
    detalle: CampeonatoDetalle,
    ahora: Long,
    soyOrganizador: Boolean,
    procesando: Boolean,
    viewModel: CampeonatoDetalleViewModel
) {
    var pestana by rememberSaveable { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkCardBackground, RoundedCornerShape(12.dp))
                .border(1.dp, CardBorderColor, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PESTANAS.forEachIndexed { indice, titulo ->
                val seleccionada = pestana == indice
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (seleccionada) PrimaryLime else Color.Transparent, RoundedCornerShape(9.dp))
                        .clickable { pestana = indice }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = titulo,
                        color = if (seleccionada) DarkBackground else TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (pestana) {
                0 -> PestanaLlaves(detalle)
                1 -> PestanaPartidos(navController, detalle, ahora, soyOrganizador, procesando, viewModel)
                else -> PestanaEquipos(navController, detalle, viewModel)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

// ---------------------------------------------------------------------
// 10.11 Llaves (y 10.14 con el campeón)
// ---------------------------------------------------------------------
@Composable
private fun PestanaLlaves(detalle: CampeonatoDetalle) {
    val campeonato = detalle.campeonato
    val final = detalle.llaves.maxByOrNull { it.ronda }

    LlaveCampeonatoView(detalle)

    if (campeonato.estado == EstadoCampeonato.FINALIZADO) {
        val campeon = detalle.nombreClub(campeonato.campeonAcademiaId)
        val subcampeonId = final?.let { if (it.ganadorAcademiaId == it.academiaAId) it.academiaBId else it.academiaAId }
        TarjetaCampeonato {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = PendienteYellow, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Campeón: ${campeon ?: "sin definir"}",
                        color = PendienteYellow,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (final != null && final.golesA != null && final.golesB != null) {
                        val penales = if (final.definicion == DefinicionLlave.PENALES) " (penales)" else ""
                        Text(
                            text = "Final: ${nombreCortoClub(detalle.nombreClub(final.academiaAId))} ${final.golesA} - " +
                                    "${final.golesB} ${nombreCortoClub(detalle.nombreClub(final.academiaBId))}$penales",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
            SeparadorCampeonato()
            FilaDato("Premio", formatearSoles(campeonato.premio ?: 0.0), PendienteYellow)
            FilaDato("Subcampeón", detalle.nombreClub(subcampeonId) ?: "-")
        }
    } else {
        val fase = detalle.fases.firstOrNull { it.estado != "FINALIZADA" }
        TarjetaCampeonato {
            FilaDato("Premio", formatearSoles(campeonato.premio ?: 0.0), PendienteYellow)
            FilaDato("Ronda actual", fase?.nombre ?: "-")
            FilaDato("Sede", detalle.sedeNombre)
        }
    }
}

// ---------------------------------------------------------------------
// 10.12 Partidos del campeonato
// ---------------------------------------------------------------------
@Composable
private fun PestanaPartidos(
    navController: NavController,
    detalle: CampeonatoDetalle,
    ahora: Long,
    soyOrganizador: Boolean,
    procesando: Boolean,
    viewModel: CampeonatoDetalleViewModel
) {
    val context = LocalContext.current
    var llaveParaPenales by remember { mutableStateOf<CampeonatoLlave?>(null) }
    var llaveParaAbrir by remember { mutableStateOf<CampeonatoLlave?>(null) }

    // El marcador (7.03) y la consola (7.01) son las pantallas de partidos que ya existen
    fun abrir(ruta: String) {
        try {
            navController.navigate(ruta)
        } catch (e: IllegalArgumentException) {
            Toast.makeText(context, "El marcador en vivo aún no está disponible en esta versión", Toast.LENGTH_SHORT).show()
        }
    }

    BannerAviso(
        icon = Icons.Outlined.Info,
        texto = "Los partidos del campeonato solo se ven aquí; no aparecen en la lista general de Partidos.",
        color = InfoBlue
    )

    detalle.fases.forEach { fase ->
        // Los cruces sin ningún club (huecos de la llave) no se listan
        val cruces = detalle.llaves.filter {
            it.faseId == fase.id && !(it.estado == EstadoLlave.FINALIZADO && it.academiaAId == null && it.academiaBId == null)
        }
        if (cruces.isNotEmpty()) {
            EtiquetaSeccion(fase.nombre)
            TarjetaCampeonato {
                cruces.forEachIndexed { indice, llave ->
                    if (indice > 0) SeparadorCampeonato()
                    FilaPartido(
                        detalle = detalle,
                        llave = llave,
                        ahora = ahora,
                        onClick = {
                            val partidoId = llave.partidoId
                            when {
                                partidoId == null -> Unit
                                soyOrganizador -> llaveParaAbrir = llave
                                else -> abrir("marcador-tiempo-real/$partidoId")
                            }
                        }
                    )

                    if (soyOrganizador) {
                        val listoParaJugar = llave.estado == EstadoLlave.PENDIENTE &&
                                llave.academiaAId != null && llave.academiaBId != null
                        if (listoParaJugar) {
                            BotonAccionPartido(
                                texto = "Iniciar partido",
                                habilitado = !procesando,
                                onClick = { viewModel.iniciarPartido(llave) }
                            )
                        }
                        if (llave.estado == EstadoLlave.POR_PENALES) {
                            BotonAccionPartido(
                                texto = "Definir ganador por penales",
                                habilitado = !procesando,
                                onClick = { llaveParaPenales = llave }
                            )
                        }
                    }
                }
            }
        }
    }

    Text(
        text = if (soyOrganizador) {
            "El partido dura 90 minutos simulados. Toca un partido para abrir la consola en vivo o el marcador."
        } else {
            "Toca un partido para ver el marcador."
        },
        color = TextMuted,
        fontSize = 11.sp,
        lineHeight = 16.sp
    )

    // Partido empatado: el organizador registra al ganador por penales
    llaveParaPenales?.let { llave ->
        val clubA = detalle.nombreClub(llave.academiaAId) ?: "Club A"
        val clubB = detalle.nombreClub(llave.academiaBId) ?: "Club B"
        AlertDialog(
            onDismissRequest = { llaveParaPenales = null },
            containerColor = DarkCardBackground,
            title = { Text("Ganador por penales", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "El partido terminó ${llave.golesA ?: 0} - ${llave.golesB ?: 0}. Elige al club que ganó la tanda de penales.",
                        color = TextLight,
                        fontSize = 14.sp
                    )
                    listOf(llave.academiaAId to clubA, llave.academiaBId to clubB).forEach { (academiaId, nombre) ->
                        Button(
                            onClick = {
                                llaveParaPenales = null
                                if (academiaId != null) viewModel.definirPorPenales(llave, academiaId)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryLime, contentColor = DarkBackground),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(nombre, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { llaveParaPenales = null }) {
                    Text("Cancelar", color = TextMuted)
                }
            }
        )
    }

    // El organizador opera la consola en vivo; también puede ver el marcador
    llaveParaAbrir?.let { llave ->
        AlertDialog(
            onDismissRequest = { llaveParaAbrir = null },
            containerColor = DarkCardBackground,
            title = {
                Text(
                    "${nombreCortoClub(detalle.nombreClub(llave.academiaAId))} vs ${nombreCortoClub(detalle.nombreClub(llave.academiaBId))}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            llaveParaAbrir = null
                            abrir("consola-envivo/${llave.partidoId}")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryLime, contentColor = DarkBackground),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Consola en vivo", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            llaveParaAbrir = null
                            abrir("marcador-tiempo-real/${llave.partidoId}")
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryLime),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Ver marcador", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { llaveParaAbrir = null }) {
                    Text("Cerrar", color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun FilaPartido(
    detalle: CampeonatoDetalle,
    llave: CampeonatoLlave,
    ahora: Long,
    onClick: () -> Unit
) {
    // En un pase directo el lado vacío no espera a nadie: no hay rival
    val sinRival = llave.definicion == DefinicionLlave.PASE_DIRECTO
    val clubA = if (sinRival && llave.academiaAId == null) "Sin rival" else nombreCortoClub(detalle.nombreClub(llave.academiaAId))
    val clubB = if (sinRival && llave.academiaBId == null) "Sin rival" else nombreCortoClub(detalle.nombreClub(llave.academiaBId))
    val ganador = nombreCortoClub(detalle.nombreClub(llave.ganadorAcademiaId))

    // Marcador: en vivo se lee del partido; al cierre queda congelado en la llave
    val enVivo = llave.partidoId?.let { detalle.golesEnVivo[it] }
    val marcador = when {
        llave.estado == EstadoLlave.EN_JUEGO -> "${enVivo?.first ?: 0} - ${enVivo?.second ?: 0}"
        llave.golesA != null && llave.golesB != null -> "${llave.golesA} - ${llave.golesB}"
        else -> "vs"
    }

    val (insignia, color) = when (llave.estado) {
        EstadoLlave.EN_JUEGO -> {
            val tiempo = RelojCampeonato.tiempo(llave.iniciadoEn, ahora)
            when (tiempo.etapa) {
                EtapaPartido.DESCANSO -> "DESCANSO" to PendienteYellow
                EtapaPartido.TERMINADO -> "CERRANDO" to TextMuted
                else -> "EN VIVO ${tiempo.minuto}'" to AtrasadoRed
            }
        }
        EstadoLlave.POR_PENALES -> "PENALES" to PendienteYellow
        EstadoLlave.FINALIZADO -> when (llave.definicion) {
            DefinicionLlave.WO -> (if (llave.ganadorAcademiaId != null) "GANA $ganador · W.O." else "W.O.") to AtrasadoRed
            DefinicionLlave.PASE_DIRECTO -> "PASE DIRECTO" to TextMuted
            DefinicionLlave.PENALES -> "FINAL · PEN. $ganador" to TextMuted
            else -> "FINAL" to TextMuted
        }
        else -> if (llave.academiaAId != null && llave.academiaBId != null) "POR JUGAR" to InfoBlue else "POR DEFINIR" to TextMuted
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = llave.partidoId != null) { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = clubA,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Text(
                text = marcador,
                color = if (marcador == "vs") TextMuted else Color.White,
                fontSize = if (marcador == "vs") 13.sp else 16.sp,
                fontWeight = if (marcador == "vs") FontWeight.Bold else FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Text(
                text = clubB,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        InsigniaCampeonato(insignia, color)
        if (llave.partidoId != null) {
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun BotonAccionPartido(texto: String, habilitado: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = habilitado,
        colors = ButtonDefaults.buttonColors(
            containerColor = PrimaryLime,
            contentColor = DarkBackground,
            disabledContainerColor = InputBackgroundColor,
            disabledContentColor = TextMuted
        ),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(texto, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------------
// 10.13 Equipos y jugadores (visibles desde el inicio del campeonato)
// ---------------------------------------------------------------------
@Composable
private fun PestanaEquipos(
    navController: NavController,
    detalle: CampeonatoDetalle,
    viewModel: CampeonatoDetalleViewModel
) {
    val jugadores by viewModel.jugadores.collectAsState()
    var clubAbierto by rememberSaveable { mutableStateOf<String?>(null) }

    detalle.clubes.forEach { club ->
        // El club que no formó su equipo perdió por W.O.
        val equipoId = club.club.academiaId.takeIf { club.club.estado != EstadoClubCampeonato.SIN_EQUIPO }
        val abierto = clubAbierto == club.club.academiaId
        val lista = equipoId?.let { jugadores[it] }

        TarjetaCampeonato(
            onClick = if (equipoId != null) {
                {
                    clubAbierto = if (abierto) null else club.club.academiaId
                    viewModel.cargarJugadores(equipoId)
                }
            } else null
        ) {
            FilaClub(
                nombre = club.nombre,
                detalle = textoEquipo(club, lista?.size)
            ) {
                if (equipoId == null) {
                    InsigniaCampeonato("W.O.", AtrasadoRed)
                } else {
                    Icon(
                        imageVector = if (abierto) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = if (abierto) PrimaryLime else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (abierto && equipoId != null) {
                SeparadorCampeonato()
                when {
                    lista == null -> CircularProgressIndicator(
                        color = PrimaryLime,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    lista.isEmpty() -> Text("Este club no tiene jugadores en el campeonato.", color = TextMuted, fontSize = 12.sp)
                    else -> lista.forEach { jugador ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { navController.navigate("player-profile/${jugador.perfil.id}") },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = jugador.usuario.name, color = Color.White, fontSize = 12.sp)
                            if (jugador.perfil.posicion.isNotBlank()) {
                                InsigniaCampeonato(jugador.perfil.posicion.uppercase(), TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    Text(
        text = "Los jugadores se ven desde el inicio del campeonato. Siguen perteneciendo a sus equipos regulares.",
        color = TextMuted,
        fontSize = 11.sp,
        lineHeight = 16.sp
    )
}

private fun textoEquipo(club: ClubInscritoUI, jugadores: Int?): String = when {
    club.club.estado == EstadoClubCampeonato.SIN_EQUIPO -> "Sin equipo confirmado"
    else -> "Equipo del campeonato · ${jugadores ?: club.jugadoresPlantel} jugadores"
}
