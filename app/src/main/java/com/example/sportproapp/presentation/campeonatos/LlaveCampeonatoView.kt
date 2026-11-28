package com.example.sportproapp.presentation.campeonatos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sportproapp.data.model.CampeonatoDetalle
import com.example.sportproapp.data.model.CampeonatoLlave
import com.example.sportproapp.data.model.DefinicionLlave
import com.example.sportproapp.data.model.EstadoLlave
import com.example.sportproapp.data.model.LlaveCampeonato
import com.example.sportproapp.presentation.auth.*
import com.example.sportproapp.presentation.mensualidades.AtrasadoRed
import com.example.sportproapp.presentation.mensualidades.PendienteYellow

private val ColorLinea = Color(0xFF2E5A4F)

private enum class EstadoCaja { NORMAL, GANO, PERDIO, EN_VIVO, WO, VACIO }

// 10.11 y 10.14: árbol de la eliminatoria. La mitad izquierda son los primeros cruces
// de cada ronda y la derecha los últimos; el campeón queda al centro.
@Composable
fun LlaveCampeonatoView(detalle: CampeonatoDetalle) {
    val cupos = detalle.campeonato.cupos ?: return
    val rondas = LlaveCampeonato.rondas(cupos)
    val llaves = detalle.llaves.associateBy { it.ronda to it.posicion }
    val final = llaves[rondas to 1]

    val anchoCaja = 40.dp
    val altoCaja = 28.dp
    val separacion = 8.dp
    val anchoCentro = 64.dp
    val altoEncabezado = 26.dp
    val paso = when (cupos) {
        16 -> 36.dp
        8 -> 52.dp
        else -> 64.dp
    }
    val cajasPorLado = cupos / 2
    val columna = anchoCaja + separacion
    val anchoTotal = columna * (rondas * 2) + anchoCentro
    val altoTotal = altoEncabezado + paso * cajasPorLado

    // Centro vertical de la caja "indice" en una ronda: en la primera ronda van una debajo
    // de otra; en las siguientes, a media altura entre las dos cajas de las que viene.
    fun centroY(ronda: Int, indice: Int): Dp =
        if (ronda == 1) altoEncabezado + paso * indice + paso / 2
        else (centroY(ronda - 1, indice * 2) + centroY(ronda - 1, indice * 2 + 1)) / 2

    fun xIzquierda(ronda: Int): Dp = columna * (ronda - 1)
    fun xDerecha(ronda: Int): Dp = anchoTotal - anchoCaja - columna * (ronda - 1)

    // Club y estado de una caja. En la final, el lado A va a la izquierda y el B a la derecha.
    fun caja(ronda: Int, indice: Int, derecha: Boolean): Pair<String, EstadoCaja> {
        val cruces = LlaveCampeonato.crucesEnRonda(cupos, ronda)
        val llave: CampeonatoLlave?
        val esLadoA: Boolean
        if (ronda == rondas) {
            llave = final
            esLadoA = !derecha
        } else {
            llave = llaves[ronda to (indice / 2 + 1 + if (derecha) cruces / 2 else 0)]
            esLadoA = indice % 2 == 0
        }
        val academiaId = if (esLadoA) llave?.academiaAId else llave?.academiaBId
        val nombre = detalle.nombreClub(academiaId)

        if (llave == null || academiaId == null || nombre == null) {
            // "?" mientras se espera al ganador anterior; "-" si es un hueco de la llave
            val esperando = llave != null && llave.estado == EstadoLlave.PENDIENTE
            return (if (esperando) "?" else "-") to EstadoCaja.VACIO
        }

        val estado = when {
            llave.estado == EstadoLlave.EN_JUEGO || llave.estado == EstadoLlave.POR_PENALES -> EstadoCaja.EN_VIVO
            llave.estado == EstadoLlave.FINALIZADO && llave.ganadorAcademiaId == academiaId -> EstadoCaja.GANO
            llave.estado == EstadoLlave.FINALIZADO && llave.definicion == DefinicionLlave.WO -> EstadoCaja.WO
            llave.estado == EstadoLlave.FINALIZADO -> EstadoCaja.PERDIO
            else -> EstadoCaja.NORMAL
        }
        return (if (estado == EstadoCaja.WO) "W.O." else siglaClub(nombre)) to estado
    }

    val campeon = final?.takeIf { it.estado == EstadoLlave.FINALIZADO }
        ?.let { detalle.nombreClub(it.ganadorAcademiaId) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DarkCardBackground, RoundedCornerShape(14.dp))
            .border(1.dp, CardBorderColor, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp)
        ) {
            Box(modifier = Modifier.size(anchoTotal, altoTotal)) {
                // Líneas que unen cada par de cajas con la caja de la siguiente ronda
                Canvas(modifier = Modifier.matchParentSize()) {
                    val grosor = 2.dp.toPx()
                    fun linea(x1: Dp, y1: Dp, x2: Dp, y2: Dp) {
                        drawLine(ColorLinea, Offset(x1.toPx(), y1.toPx()), Offset(x2.toPx(), y2.toPx()), grosor)
                    }
                    for (ronda in 1 until rondas) {
                        val cajas = cajasPorLado shr (ronda - 1)
                        for (indice in 0 until cajas step 2) {
                            val y1 = centroY(ronda, indice)
                            val y2 = centroY(ronda, indice + 1)
                            val yMedio = centroY(ronda + 1, indice / 2)

                            val salidaIzq = xIzquierda(ronda) + anchoCaja
                            val codoIzq = salidaIzq + separacion / 2
                            linea(salidaIzq, y1, codoIzq, y1)
                            linea(salidaIzq, y2, codoIzq, y2)
                            linea(codoIzq, y1, codoIzq, y2)
                            linea(codoIzq, yMedio, xIzquierda(ronda + 1), yMedio)

                            val salidaDer = xDerecha(ronda)
                            val codoDer = salidaDer - separacion / 2
                            linea(salidaDer, y1, codoDer, y1)
                            linea(salidaDer, y2, codoDer, y2)
                            linea(codoDer, y1, codoDer, y2)
                            linea(codoDer, yMedio, xDerecha(ronda + 1) + anchoCaja, yMedio)
                        }
                    }
                    // Finalistas hacia el trofeo
                    val yFinal = centroY(rondas, 0)
                    linea(xIzquierda(rondas) + anchoCaja, yFinal, xIzquierda(rondas) + columna, yFinal)
                    linea(xDerecha(rondas) - separacion, yFinal, xDerecha(rondas), yFinal)
                }

                for (ronda in 1..rondas) {
                    val titulo = when (LlaveCampeonato.crucesEnRonda(cupos, ronda)) {
                        8 -> "8vos"
                        4 -> "4tos"
                        2 -> "Semis"
                        else -> "Final"
                    }
                    listOf(false, true).forEach { derecha ->
                        val x = if (derecha) xDerecha(ronda) else xIzquierda(ronda)
                        Text(
                            text = titulo,
                            color = TextMuted,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .offset(x = x, y = 4.dp)
                                .width(anchoCaja)
                        )
                        for (indice in 0 until (cajasPorLado shr (ronda - 1))) {
                            val (texto, estado) = caja(ronda, indice, derecha)
                            CajaEquipo(
                                texto = texto,
                                estado = estado,
                                modifier = Modifier
                                    .offset(x = x, y = centroY(ronda, indice) - altoCaja / 2)
                                    .size(anchoCaja, altoCaja)
                            )
                        }
                    }
                }

                // Trofeo al centro
                Column(
                    modifier = Modifier
                        .offset(x = columna * rondas, y = centroY(rondas, 0) - 40.dp)
                        .size(anchoCentro, 80.dp)
                        .background(PendienteYellow.copy(alpha = if (campeon != null) 0.2f else 0.08f), RoundedCornerShape(12.dp))
                        .border(if (campeon != null) 2.dp else 1.5.dp, PendienteYellow, RoundedCornerShape(12.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = PendienteYellow, modifier = Modifier.size(28.dp))
                    if (campeon != null) {
                        Text(siglaClub(campeon), color = PendienteYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("CAMPEÓN", color = PendienteYellow, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Lima = ganó · rojo = en vivo · W.O. = sin equipo confirmado",
            color = TextMuted,
            fontSize = 10.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CajaEquipo(texto: String, estado: EstadoCaja, modifier: Modifier) {
    val colorBorde = when (estado) {
        EstadoCaja.GANO -> PrimaryLime
        EstadoCaja.EN_VIVO -> AtrasadoRed
        EstadoCaja.WO -> AtrasadoRed.copy(alpha = 0.5f)
        else -> CardBorderColor
    }
    val colorTexto = when (estado) {
        EstadoCaja.GANO -> PrimaryLime
        EstadoCaja.WO -> AtrasadoRed
        EstadoCaja.PERDIO, EstadoCaja.VACIO -> TextMuted
        else -> Color.White
    }
    Box(
        modifier = modifier
            .background(if (estado == EstadoCaja.GANO) TarjetaResaltada else DarkBackground, RoundedCornerShape(8.dp))
            .border(
                if (estado == EstadoCaja.GANO || estado == EstadoCaja.EN_VIVO) 1.5.dp else 1.dp,
                colorBorde,
                RoundedCornerShape(8.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = texto,
            color = colorTexto,
            fontSize = if (estado == EstadoCaja.WO) 9.sp else 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
