package com.example.sportproapp.presentation.campeonatos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sportproapp.data.model.Campeonato
import com.example.sportproapp.data.model.ClubInscritoUI
import com.example.sportproapp.data.model.EstadoCampeonato
import com.example.sportproapp.data.model.inscripcionVencida
import com.example.sportproapp.presentation.auth.*
import com.example.sportproapp.presentation.mensualidades.AtrasadoRed
import com.example.sportproapp.presentation.mensualidades.PagadoGreen
import com.example.sportproapp.presentation.mensualidades.PendienteYellow

// Fondo de las tarjetas resaltadas (Figma: card2)
val TarjetaResaltada = Color(0xFF102621)

// Texto y color de la insignia según el estado del campeonato (10.01)
fun insigniaCampeonato(campeonato: Campeonato, inscritos: Int): Pair<String, Color> = when (campeonato.estado) {
    EstadoCampeonato.INSCRIPCION -> when {
        campeonato.inscripcionVencida() -> "INSCRIPCIÓN CERRADA" to TextMuted
        inscritos >= (campeonato.cupos ?: 0) -> "CUPOS COMPLETOS" to PagadoGreen
        else -> "INSCRIPCIÓN ABIERTA" to PendienteYellow
    }
    EstadoCampeonato.EN_CURSO -> "EN CURSO" to PagadoGreen
    EstadoCampeonato.FINALIZADO -> "FINALIZADO" to TextMuted
    else -> "CANCELADO" to AtrasadoRed
}

// "Sub-15" -> "Sub-15 (y menores)": se puede jugar en una categoría superior, nunca en una inferior
fun textoCategoria(categoria: String?): String = when {
    categoria.isNullOrBlank() -> "-"
    categoria == "Libre" -> "Libre"
    else -> "$categoria (y menores)"
}

// Sigla del club para el escudo y las llaves: "Academia Tigres" -> "TIG", "Club Leones" -> "LEO"
fun siglaClub(nombre: String, letras: Int = 3): String {
    val genericas = setOf("club", "academia", "escuela", "deportivo", "deportiva", "de", "fc", "cd")
    val palabra = nombre.split(" ").firstOrNull { it.isNotBlank() && it.lowercase() !in genericas }
        ?: nombre.trim()
    return palabra.take(letras).uppercase()
}

// Nombre corto para los cruces: "Academia Tigres" -> "Tigres"
fun nombreCortoClub(nombre: String?): String {
    if (nombre.isNullOrBlank()) return "Por definir"
    val genericas = setOf("club", "academia", "escuela", "deportivo", "deportiva", "fc", "cd")
    val palabras = nombre.split(" ").filter { it.isNotBlank() && it.lowercase() !in genericas }
    return palabras.joinToString(" ").ifBlank { nombre.trim() }
}

@Composable
fun InsigniaCampeonato(texto: String, color: Color) {
    Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(6.dp)) {
        Text(
            text = texto,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun EtiquetaSeccion(texto: String) {
    Text(
        text = texto.uppercase(),
        color = TextMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp
    )
}

@Composable
fun TarjetaCampeonato(
    modifier: Modifier = Modifier,
    colorBorde: Color = CardBorderColor,
    onClick: (() -> Unit)? = null,
    contenido: @Composable ColumnScope.() -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkCardBackground),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colorBorde),
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = contenido
        )
    }
}

@Composable
fun SeparadorCampeonato() {
    HorizontalDivider(color = CardBorderColor, thickness = 1.dp)
}

// Barra de avance de los cupos
@Composable
fun BarraCupos(inscritos: Int, cupos: Int) {
    LinearProgressIndicator(
        progress = { if (cupos > 0) (inscritos.toFloat() / cupos).coerceIn(0f, 1f) else 0f },
        color = PrimaryLime,
        trackColor = CardBorderColor,
        drawStopIndicator = {},
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
    )
}

// Tarjeta "5 / 8 clubes inscritos" (10.04 y 10.07)
@Composable
fun TarjetaCupos(campeonato: Campeonato, inscritos: Int, organizador: String, detalle: String) {
    val cupos = campeonato.cupos ?: 0
    val (texto, color) = insigniaCampeonato(campeonato, inscritos)
    TarjetaCampeonato {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            InsigniaCampeonato(texto, color)
            Text(text = "Organiza: $organizador", color = TextMuted, fontSize = 11.sp)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(text = inscritos.toString(), color = PrimaryLime, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "/ $cupos clubes inscritos",
                color = TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 7.dp)
            )
        }
        BarraCupos(inscritos, cupos)
        Text(text = detalle, color = TextMuted, fontSize = 11.sp)
    }
}

@Composable
fun EscudoClub(nombre: String, color: Color = PrimaryLime) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(TarjetaResaltada, RoundedCornerShape(10.dp))
            .border(1.dp, CardBorderColor, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(text = siglaClub(nombre, 2), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun FilaClub(
    nombre: String,
    detalle: String,
    derecha: @Composable () -> Unit = {}
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        EscudoClub(nombre)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = nombre, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(text = detalle, color = TextMuted, fontSize = 11.sp)
        }
        derecha()
    }
}

// Lista de clubes inscritos. Antes del inicio solo se ven los clubes, no sus jugadores.
@Composable
fun TarjetaClubes(
    clubes: List<ClubInscritoUI>,
    organizadorId: String?,
    miAcademiaId: String?,
    mostrarEstadoEquipo: Boolean
) {
    TarjetaCampeonato {
        clubes.forEachIndexed { indice, club ->
            if (indice > 0) SeparadorCampeonato()
            FilaClub(
                nombre = club.nombre,
                detalle = when (club.club.academiaId) {
                    organizadorId -> "Organizador"
                    miAcademiaId -> "Tu club"
                    else -> "Inscrito"
                }
            ) {
                if (mostrarEstadoEquipo) {
                    if (club.club.equipoCampeonatoId != null) {
                        InsigniaCampeonato("EQUIPO LISTO", PagadoGreen)
                    } else {
                        InsigniaCampeonato("ARMANDO EQUIPO", PendienteYellow)
                    }
                }
            }
        }
    }
}

// Opción redonda: categoría, número de clubes y filtros
@Composable
fun ChipCampeonato(
    texto: String,
    seleccionado: Boolean,
    bloqueado: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .background(if (seleccionado) PrimaryLime else DarkCardBackground, RoundedCornerShape(50))
            .border(1.dp, if (seleccionado) PrimaryLime else CardBorderColor, RoundedCornerShape(50))
            .clickable(enabled = !bloqueado) { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (bloqueado) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = TextMuted, modifier = Modifier.size(11.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = texto,
            color = if (seleccionado) DarkBackground else TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun BotonCampeonato(
    texto: String,
    icono: ImageVector? = null,
    habilitado: Boolean = true,
    cargando: Boolean = false,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = habilitado && !cargando,
        colors = ButtonDefaults.buttonColors(
            containerColor = PrimaryLime,
            contentColor = DarkBackground,
            disabledContainerColor = DarkCardBackground,
            disabledContentColor = TextMuted
        ),
        border = if (habilitado) null else BorderStroke(1.dp, CardBorderColor),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        if (cargando) {
            CircularProgressIndicator(color = PrimaryLime, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else {
            if (icono != null) {
                Icon(icono, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(text = texto, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun BotonSecundarioCampeonato(texto: String, icono: ImageVector? = null, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = DarkCardBackground, contentColor = Color.White),
        border = BorderStroke(1.dp, CardBorderColor),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        if (icono != null) {
            Icon(icono, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = texto, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
