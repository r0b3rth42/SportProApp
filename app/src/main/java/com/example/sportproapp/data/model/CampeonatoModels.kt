package com.example.sportproapp.data.model

import java.util.Calendar
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// Estados del campeonato, del club inscrito y de cada cruce de la llave
object EstadoCampeonato {
    const val INSCRIPCION = "INSCRIPCION"
    const val EN_CURSO = "EN_CURSO"
    const val FINALIZADO = "FINALIZADO"
    const val CANCELADO = "CANCELADO"
}

object EstadoClubCampeonato {
    const val INSCRITO = "INSCRITO"
    const val EQUIPO_CONFIRMADO = "EQUIPO_CONFIRMADO"
    const val SIN_EQUIPO = "SIN_EQUIPO"
}

object EstadoLlave {
    const val PENDIENTE = "PENDIENTE"
    const val EN_JUEGO = "EN_JUEGO"
    const val POR_PENALES = "POR_PENALES"
    const val FINALIZADO = "FINALIZADO"
}

object DefinicionLlave {
    const val JUGADO = "JUGADO"
    const val PENALES = "PENALES"
    const val WO = "WO"
    const val PASE_DIRECTO = "PASE_DIRECTO"
}

val CATEGORIAS_CAMPEONATO = listOf("Sub-13", "Sub-15", "Sub-17", "Libre")
val CUPOS_CAMPEONATO = listOf(4, 8, 16)

// Tabla campeonato_club: se inscribe el club (academia), no un equipo
@Serializable
data class CampeonatoClub(
    @SerialName("id") val id: String? = null,
    @SerialName("campeonato_id") val campeonatoId: Long,
    @SerialName("academia_id") val academiaId: String,
    @SerialName("inscrito_por") val inscritoPor: String? = null,
    @SerialName("fecha_inscripcion") val fechaInscripcion: String? = null,
    @SerialName("numero_cupo") val numeroCupo: Int = 0,
    @SerialName("monto_pagado") val montoPagado: Double = 0.0,
    @SerialName("metodo_pago") val metodoPago: String? = null,
    @SerialName("numero_operacion") val numeroOperacion: String? = null,   // lo genera la BD: SIM-100001
    @SerialName("estado") val estado: String = EstadoClubCampeonato.INSCRITO,
    @SerialName("equipo_campeonato_id") val equipoCampeonatoId: String? = null
)

// Tabla campeonato_llave: un cruce de la eliminatoria
@Serializable
data class CampeonatoLlave(
    @SerialName("id") val id: String? = null,
    @SerialName("campeonato_id") val campeonatoId: Long,
    @SerialName("fase_id") val faseId: Long,
    @SerialName("ronda") val ronda: Int,
    @SerialName("posicion") val posicion: Int,
    @SerialName("academia_a_id") val academiaAId: String? = null,
    @SerialName("academia_b_id") val academiaBId: String? = null,
    @SerialName("partido_id") val partidoId: Long? = null,
    @SerialName("iniciado_en") val iniciadoEn: String? = null,
    @SerialName("goles_a") val golesA: Int? = null,
    @SerialName("goles_b") val golesB: Int? = null,
    @SerialName("ganador_academia_id") val ganadorAcademiaId: String? = null,
    @SerialName("estado") val estado: String = EstadoLlave.PENDIENTE,
    @SerialName("definicion") val definicion: String? = null
)

// Datos del formulario 10.03
data class NuevoCampeonato(
    val nombre: String,
    val categoria: String,
    val cupos: Int,
    val cierreMs: Long,
    val monto: Double,
    val premio: Double,
    val sedeId: String,
    val bases: String?
)

// Tarjeta de la lista 10.01
data class CampeonatoResumen(
    val campeonato: Campeonato,
    val organizadorNombre: String,
    val inscritos: Int,
    val miClubInscrito: Boolean,
    val soyOrganizador: Boolean,
    val campeonNombre: String?
)

// Club inscrito con su nombre y el de su equipo de campeonato (si ya lo confirmó)
data class ClubInscritoUI(
    val club: CampeonatoClub,
    val nombre: String,
    val equipoNombre: String?,
    val jugadoresPlantel: Int = 0   // jugadores que el club vinculó al campeonato
) {
    // Confirmado = el club formó su equipo con el mínimo de jugadores
    val equipoConfirmado: Boolean
        get() = club.equipoCampeonatoId != null && jugadoresPlantel >= MIN_JUGADORES_CAMPEONATO
}

// Tabla campeonato_jugador: jugador que un club inscrito lleva al campeonato
@Serializable
data class CampeonatoJugador(
    @SerialName("campeonato_id") val campeonatoId: Long,
    @SerialName("academia_id") val academiaId: String,
    @SerialName("jugador_id") val jugadorId: String
)

// 10.15 Jugador del club que califica para el campeonato
data class JugadorCandidato(
    val jugador: JugadorConUsuario,
    val equipoNombre: String?,      // null = sin equipo
    val elegido: Boolean
)

// Mínimo de jugadores para que el equipo del campeonato quede confirmado
const val MIN_JUGADORES_CAMPEONATO = 11

// "Sub-15" acepta a quien cumple 15 años o menos en el año; "Libre" acepta a todos
fun calificaParaCategoria(fechaNacimiento: String?, categoria: String?): Boolean {
    val edadMaxima = categoria?.removePrefix("Sub-")?.toIntOrNull() ?: return true
    val nacimiento = fechaNacimiento?.take(4)?.toIntOrNull() ?: return false
    return Calendar.getInstance().get(Calendar.YEAR) - nacimiento <= edadMaxima
}

// Todo lo que muestra la pantalla del campeonato (10.04 a 10.14)
data class CampeonatoDetalle(
    val campeonato: Campeonato,
    val organizadorNombre: String,
    val sedeNombre: String,
    val clubes: List<ClubInscritoUI>,
    val fases: List<FaseCampeonato>,
    val llaves: List<CampeonatoLlave>,
    val golesEnVivo: Map<Long, Pair<Int, Int>>   // partidoId -> (goles A, goles B) de los partidos en juego
) {
    fun nombreClub(academiaId: String?): String? = clubes.firstOrNull { it.club.academiaId == academiaId }?.nombre
}

// --- Reloj simulado del partido de campeonato ---
// 1 minuto de juego = 1 segundo: 1er tiempo 45 s, descanso 15 s, 2do tiempo 45 s.
enum class EtapaPartido { PRIMER_TIEMPO, DESCANSO, SEGUNDO_TIEMPO, TERMINADO }

data class TiempoPartido(val etapa: EtapaPartido, val minuto: Int)

object RelojCampeonato {
    private const val SEGUNDOS_POR_MINUTO = 1
    private const val TIEMPO_SEG = 45 * SEGUNDOS_POR_MINUTO
    private const val DESCANSO_SEG = 15 * SEGUNDOS_POR_MINUTO
    const val DURACION_SEG = TIEMPO_SEG * 2 + DESCANSO_SEG

    fun tiempo(iniciadoEn: String?, ahoraMs: Long): TiempoPartido {
        val inicio = parsearInstante(iniciadoEn) ?: return TiempoPartido(EtapaPartido.PRIMER_TIEMPO, 0)
        val segundos = ((ahoraMs - inicio) / 1000).coerceAtLeast(0)
        return when {
            segundos < TIEMPO_SEG ->
                TiempoPartido(EtapaPartido.PRIMER_TIEMPO, (segundos / SEGUNDOS_POR_MINUTO).toInt())
            segundos < TIEMPO_SEG + DESCANSO_SEG ->
                TiempoPartido(EtapaPartido.DESCANSO, 45)
            segundos < DURACION_SEG ->
                TiempoPartido(EtapaPartido.SEGUNDO_TIEMPO, 45 + ((segundos - TIEMPO_SEG - DESCANSO_SEG) / SEGUNDOS_POR_MINUTO).toInt())
            else -> TiempoPartido(EtapaPartido.TERMINADO, 90)
        }
    }

    fun terminado(iniciadoEn: String?, ahoraMs: Long): Boolean =
        tiempo(iniciadoEn, ahoraMs).etapa == EtapaPartido.TERMINADO
}

// --- Llave de eliminación directa ---
// El ganador de (ronda, posicion) pasa a (ronda + 1, (posicion + 1) / 2):
// posición impar -> lado A, posición par -> lado B.
object LlaveCampeonato {

    fun rondas(cupos: Int): Int = when (cupos) {
        4 -> 2
        8 -> 3
        else -> 4
    }

    // Cantidad de cruces de una ronda: 8 cupos -> ronda 1 = 4, ronda 2 = 2, ronda 3 = 1
    fun crucesEnRonda(cupos: Int, ronda: Int): Int = cupos shr ronda

    // Nombre y tipo_fase según la cantidad de cruces
    fun fase(cruces: Int): Pair<String, String> = when (cruces) {
        8 -> "Octavos de final" to "OCTAVOS"
        4 -> "Cuartos de final" to "CUARTOS"
        2 -> "Semifinales" to "SEMIFINAL"
        else -> "Final" to "FINAL"
    }

    // Arma la llave vacía y reparte los clubes (ya en orden aleatorio) en la primera ronda.
    // Primero se llena el lado A de cada cruce y luego el lado B, para repartir
    // los huecos cuando hay menos clubes que cupos.
    fun sortear(
        campeonatoId: Long,
        cupos: Int,
        fasePorRonda: Map<Int, Long>,
        academiasSorteadas: List<String>
    ): List<CampeonatoLlave> {
        val mitad = cupos / 2
        val llaves = mutableListOf<CampeonatoLlave>()
        for (ronda in 1..rondas(cupos)) {
            for (posicion in 1..crucesEnRonda(cupos, ronda)) {
                llaves.add(
                    CampeonatoLlave(
                        campeonatoId = campeonatoId,
                        faseId = fasePorRonda.getValue(ronda),
                        ronda = ronda,
                        posicion = posicion,
                        academiaAId = if (ronda == 1) academiasSorteadas.getOrNull(posicion - 1) else null,
                        academiaBId = if (ronda == 1) academiasSorteadas.getOrNull(mitad + posicion - 1) else null
                    )
                )
            }
        }
        return llaves
    }

    // Resuelve lo que no necesita jugarse y pasa a los ganadores a la siguiente ronda:
    //   * rival sin equipo confirmado  -> gana por W.O.
    //   * sin rival (hueco en la llave) -> pase directo
    fun resolver(llaves: List<CampeonatoLlave>, academiasConEquipo: Set<String>): List<CampeonatoLlave> {
        val mapa = llaves.associateBy { it.ronda to it.posicion }.toMutableMap()
        val ultimaRonda = llaves.maxOfOrNull { it.ronda } ?: return llaves

        for (ronda in 1..ultimaRonda) {
            val posiciones = mapa.keys.filter { it.first == ronda }.map { it.second }.sorted()
            for (posicion in posiciones) {
                var llave = mapa.getValue(ronda to posicion)

                if (llave.estado == EstadoLlave.PENDIENTE) {
                    // Desde la segunda ronda, esperar a que terminen los dos cruces anteriores
                    val previasCerradas = ronda == 1 || listOf(posicion * 2 - 1, posicion * 2).all {
                        mapa[(ronda - 1) to it]?.estado == EstadoLlave.FINALIZADO
                    }
                    if (previasCerradas) {
                        val a = llave.academiaAId
                        val b = llave.academiaBId
                        val aPuede = a != null && a in academiasConEquipo
                        val bPuede = b != null && b in academiasConEquipo
                        if (!(aPuede && bPuede)) {
                            val ganador = if (aPuede) a else if (bPuede) b else null
                            val huboRival = if (aPuede) b != null else if (bPuede) a != null else (a != null || b != null)
                            llave = llave.copy(
                                estado = EstadoLlave.FINALIZADO,
                                ganadorAcademiaId = ganador,
                                definicion = if (huboRival) DefinicionLlave.WO else DefinicionLlave.PASE_DIRECTO
                            )
                            mapa[ronda to posicion] = llave
                        }
                    }
                }

                // El ganador sube a la siguiente ronda
                val ganador = llave.ganadorAcademiaId
                val siguiente = mapa[(ronda + 1) to ((posicion + 1) / 2)]
                if (llave.estado == EstadoLlave.FINALIZADO && ganador != null && siguiente != null) {
                    mapa[(ronda + 1) to ((posicion + 1) / 2)] =
                        if (posicion % 2 == 1) siguiente.copy(academiaAId = ganador) else siguiente.copy(academiaBId = ganador)
                }
            }
        }
        return llaves.map { mapa.getValue(it.ronda to it.posicion) }
    }
}

// --- Utilidades de fecha del módulo ---

// Timestamp de Supabase ("2026-11-28T04:59:00.123+00:00") a milisegundos
fun parsearInstante(timestamp: String?): Long? {
    if (timestamp.isNullOrBlank() || timestamp.length < 19) return null
    return try {
        val entrada = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        entrada.timeZone = TimeZone.getTimeZone("UTC")
        val base = entrada.parse(timestamp.take(19).replace(' ', 'T'))?.time ?: return null
        // Supabase responde en UTC; si llegara con otro desfase (+05:30, -05:00) se descuenta
        val desfase = Regex("([+-])(\\d{2}):?(\\d{2})$").find(timestamp.drop(19))
        if (desfase == null) {
            base
        } else {
            val (signo, horas, minutos) = desfase.destructured
            val ms = (horas.toInt() * 60 + minutos.toInt()) * 60_000L
            if (signo == "+") base - ms else base + ms
        }
    } catch (e: Exception) {
        null
    }
}

// Milisegundos a timestamp UTC para guardar en Supabase: "2026-11-28T04:59:00Z"
fun instanteIso(ms: Long): String {
    val salida = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    salida.timeZone = TimeZone.getTimeZone("UTC")
    return salida.format(Date(ms))
}

// "28/11 · 23:59" en la hora del celular
fun formatearCierre(timestamp: String?): String {
    val ms = parsearInstante(timestamp) ?: return "-"
    return SimpleDateFormat("dd/MM · HH:mm", Locale.US).format(Date(ms))
}

// "28/11" en la hora del celular
fun formatearDiaMes(timestamp: String?): String {
    val ms = parsearInstante(timestamp) ?: return "-"
    return SimpleDateFormat("dd/MM", Locale.US).format(Date(ms))
}

fun Campeonato.inscripcionVencida(ahoraMs: Long = System.currentTimeMillis()): Boolean {
    val cierre = parsearInstante(fechaCierreInscripcion) ?: return false
    return ahoraMs >= cierre
}
