package com.example.sportproapp.data.remote.supabase

import android.util.Log
import com.example.sportproapp.data.model.Academia
import com.example.sportproapp.data.model.Campeonato
import com.example.sportproapp.data.model.CampeonatoClub
import com.example.sportproapp.data.model.CampeonatoDetalle
import com.example.sportproapp.data.model.CampeonatoJugador
import com.example.sportproapp.data.model.CampeonatoLlave
import com.example.sportproapp.data.model.CampeonatoResumen
import com.example.sportproapp.data.model.ClubInscritoUI
import com.example.sportproapp.data.model.CondicionEquipo
import com.example.sportproapp.data.model.DefinicionLlave
import com.example.sportproapp.data.model.Equipo
import com.example.sportproapp.data.model.EstadoCampeonato
import com.example.sportproapp.data.model.EstadoClubCampeonato
import com.example.sportproapp.data.model.EstadoLlave
import com.example.sportproapp.data.model.JugadorCandidato
import com.example.sportproapp.data.model.JugadorConUsuario
import com.example.sportproapp.data.model.JugadorPerfil
import com.example.sportproapp.data.model.Usuarios
import com.example.sportproapp.data.model.FaseCampeonato
import com.example.sportproapp.data.model.LlaveCampeonato
import com.example.sportproapp.data.model.MIN_JUGADORES_CAMPEONATO
import com.example.sportproapp.data.model.MetodoPago
import com.example.sportproapp.data.model.Notificacion
import com.example.sportproapp.data.model.NuevoCampeonato
import com.example.sportproapp.data.model.Partido
import com.example.sportproapp.data.model.PartidoEquipo
import com.example.sportproapp.data.model.RelojCampeonato
import com.example.sportproapp.data.model.Sede
import com.example.sportproapp.data.model.formatearDiaMes
import com.example.sportproapp.data.model.formatearSoles
import com.example.sportproapp.data.model.calificaParaCategoria
import com.example.sportproapp.data.model.inscripcionVencida
import com.example.sportproapp.data.model.instanteIso
import com.example.sportproapp.data.remote.supabase
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Datos mínimos de los administradores, para los avisos
@Serializable
private data class AdminAcademia(
    @SerialName("id") val id: String,
    @SerialName("academia_id") val academiaId: String? = null
)

// Solo lo necesario para contar el plantel de cada club
@Serializable
private data class ClubDeJugador(
    @SerialName("academia_id") val academiaId: String
)

object CampeonatoRepository {
    private const val TAG = "CampeonatoRepository"

    // =====================================================================
    // Lecturas
    // =====================================================================

    // 10.01 Lista de campeonatos. Los que no tienen organizador son el campeonato
    // por defecto de los partidos oficiales y no se muestran.
    suspend fun getCampeonatos(miAcademiaId: String?): Result<List<CampeonatoResumen>> {
        return try {
            val campeonatos = supabase.from("campeonato")
                .select()
                .decodeList<Campeonato>()
                .filter { it.academiaOrganizadoraId != null && it.id != null }

            if (campeonatos.isEmpty()) return Result.success(emptyList())

            val clubes = supabase.from("campeonato_club")
                .select {
                    filter { isIn("campeonato_id", campeonatos.map { it.id!! }) }
                }
                .decodeList<CampeonatoClub>()
                .groupBy { it.campeonatoId }

            val academias = nombresAcademias()

            val lista = campeonatos
                .sortedByDescending { it.id }
                .map { campeonato ->
                    val inscritos = clubes[campeonato.id].orEmpty()
                    CampeonatoResumen(
                        campeonato = campeonato,
                        organizadorNombre = academias[campeonato.academiaOrganizadoraId] ?: "Club",
                        inscritos = inscritos.size,
                        miClubInscrito = miAcademiaId != null && inscritos.any { it.academiaId == miAcademiaId },
                        soyOrganizador = miAcademiaId != null && campeonato.academiaOrganizadoraId == miAcademiaId,
                        campeonNombre = campeonato.campeonAcademiaId?.let { academias[it] }
                    )
                }
            Result.success(lista)
        } catch (e: Exception) {
            Log.e(TAG, "Error al listar campeonatos", e)
            Result.failure(e)
        }
    }

    // 10.04 a 10.14 Detalle del campeonato. Si está en curso, primero cierra los partidos
    // cuyo tiempo ya se cumplió y pasa a los ganadores a la siguiente ronda.
    suspend fun getDetalle(campeonatoId: Long): Result<CampeonatoDetalle> {
        return try {
            var campeonato = leerCampeonato(campeonatoId)
            var clubes = leerClubes(campeonatoId)
            var llaves = leerLlaves(campeonatoId)

            if (campeonato.estado == EstadoCampeonato.EN_CURSO) {
                llaves = sincronizar(campeonato, clubes, llaves)
                campeonato = leerCampeonato(campeonatoId)
                clubes = leerClubes(campeonatoId)
            }

            val academias = nombresAcademias()

            val equipoIds = clubes.mapNotNull { it.equipoCampeonatoId }
            val equipos = if (equipoIds.isEmpty()) emptyMap() else {
                supabase.from("equipos")
                    .select { filter { isIn("id", equipoIds) } }
                    .decodeList<Equipo>()
                    .associateBy { it.id }
            }
            val plantel = contarPlantel(campeonatoId)

            val sedeNombre = campeonato.sedeId?.let { sedeId ->
                supabase.from("sedes")
                    .select { filter { eq("id", sedeId) } }
                    .decodeList<Sede>()
                    .firstOrNull()?.nombre
            } ?: "-"

            val fases = supabase.from("fase_campeonato")
                .select { filter { eq("campeonato_id", campeonatoId) } }
                .decodeList<FaseCampeonato>()
                .sortedBy { it.orden }

            // Marcador de los partidos que se están jugando
            val partidosEnJuego = llaves.filter { it.estado == EstadoLlave.EN_JUEGO }.mapNotNull { it.partidoId }
            val golesEnVivo = if (partidosEnJuego.isEmpty()) emptyMap() else {
                supabase.from("partido_equipo")
                    .select { filter { isIn("partido_id", partidosEnJuego) } }
                    .decodeList<PartidoEquipo>()
                    .groupBy { it.partidoId }
                    .mapValues { (_, filas) -> golesDe(filas) }
            }

            Result.success(
                CampeonatoDetalle(
                    campeonato = campeonato,
                    organizadorNombre = academias[campeonato.academiaOrganizadoraId] ?: "Club",
                    sedeNombre = sedeNombre,
                    clubes = clubes.sortedBy { it.numeroCupo }.map { club ->
                        ClubInscritoUI(
                            club = club,
                            nombre = academias[club.academiaId] ?: "Club",
                            equipoNombre = club.equipoCampeonatoId?.let { equipos[it]?.nombre },
                            jugadoresPlantel = plantel[club.academiaId] ?: 0
                        )
                    },
                    fases = fases,
                    llaves = llaves.sortedWith(compareBy({ it.ronda }, { it.posicion })),
                    golesEnVivo = golesEnVivo
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error al cargar el campeonato $campeonatoId", e)
            Result.failure(Exception(e.message ?: "No se pudo cargar el campeonato"))
        }
    }

    // =====================================================================
    // 10.03 Publicar
    // =====================================================================

    // El club organizador queda inscrito: ocupa el cupo 1 y no paga.
    suspend fun publicar(datos: NuevoCampeonato, academiaId: String, usuarioId: String): Result<Long> {
        return try {
            if (datos.nombre.isBlank()) throw Exception("Ingresa el nombre del campeonato")
            if (datos.cupos !in listOf(4, 8, 16)) throw Exception("El número de clubes debe ser 4, 8 o 16")
            if (datos.cierreMs <= System.currentTimeMillis()) throw Exception("El cierre de inscripción debe ser una fecha futura")
            if (datos.monto < 0 || datos.premio < 0) throw Exception("El monto y el premio no pueden ser negativos")

            val fechaCierre = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(datos.cierreMs))

            val campeonato = supabase.from("campeonato")
                .insert(
                    buildJsonObject {
                        put("nombre", datos.nombre.trim())
                        put("temporada", fechaCierre.take(4))
                        put("fecha_inicio", fechaCierre)
                        put("fecha_fin", fechaCierre)
                        put("estado", EstadoCampeonato.INSCRIPCION)
                        put("academia_organizadora_id", academiaId)
                        put("categoria", datos.categoria)
                        put("cupos", datos.cupos)
                        put("fecha_cierre_inscripcion", instanteIso(datos.cierreMs))
                        put("monto_inscripcion", datos.monto)
                        put("premio", datos.premio)
                        put("sede_id", datos.sedeId)
                        putONull("bases", datos.bases?.trim()?.takeIf { it.isNotEmpty() })
                        put("creado_por", usuarioId)
                    }
                ) {
                    select()
                }
                .decodeSingle<Campeonato>()

            val campeonatoId = campeonato.id ?: throw Exception("No se pudo obtener el id del campeonato")

            supabase.from("campeonato_club").insert(
                buildJsonObject {
                    put("campeonato_id", campeonatoId)
                    put("academia_id", academiaId)
                    put("inscrito_por", usuarioId)
                    put("numero_cupo", 1)
                    put("monto_pagado", 0)
                    put("numero_operacion", JsonNull)
                }
            )

            val organizador = nombresAcademias()[academiaId] ?: "Un club"
            notificarAdministradores(
                campeonatoId = campeonatoId,
                titulo = "Nuevo campeonato: ${datos.nombre.trim()}",
                mensaje = "$organizador abrió la inscripción para ${datos.cupos} clubes hasta el " +
                        "${formatearDiaMes(instanteIso(datos.cierreMs))}. Inscripción ${formatearSoles(datos.monto)} · " +
                        "premio ${formatearSoles(datos.premio)}.",
                soloAcademias = null,
                excluirAcademia = academiaId
            )

            Result.success(campeonatoId)
        } catch (e: Exception) {
            Log.e(TAG, "Error al publicar el campeonato", e)
            Result.failure(Exception(e.message ?: "No se pudo publicar el campeonato"))
        }
    }

    // =====================================================================
    // 10.08 Inscribir mi club (pago simulado)
    // =====================================================================

    // El cupo se toma con un número único por campeonato: si dos clubes intentan
    // el mismo a la vez, la BD rechaza al segundo y aquí se vuelve a intentar con otro.
    suspend fun inscribirClub(
        campeonatoId: Long,
        academiaId: String,
        usuarioId: String,
        metodo: MetodoPago
    ): Result<CampeonatoClub> {
        return try {
            var inscripcion: CampeonatoClub? = null
            var intento = 0

            while (inscripcion == null) {
                intento++
                val campeonato = leerCampeonato(campeonatoId)
                val clubes = leerClubes(campeonatoId)
                val cupos = campeonato.cupos ?: 0

                if (campeonato.estado != EstadoCampeonato.INSCRIPCION || campeonato.inscripcionVencida()) {
                    throw Exception("La inscripción de este campeonato ya cerró")
                }
                if (clubes.any { it.academiaId == academiaId }) {
                    throw Exception("Tu club ya está inscrito en este campeonato")
                }
                val cupoLibre = (1..cupos).firstOrNull { numero -> clubes.none { it.numeroCupo == numero } }
                    ?: throw Exception("Ya no quedan cupos en este campeonato")

                try {
                    inscripcion = supabase.from("campeonato_club")
                        .insert(
                            buildJsonObject {
                                put("campeonato_id", campeonatoId)
                                put("academia_id", academiaId)
                                put("inscrito_por", usuarioId)
                                put("numero_cupo", cupoLibre)
                                put("monto_pagado", campeonato.montoInscripcion ?: 0.0)
                                put("metodo_pago", metodo.name)
                            }
                        ) {
                            select()
                        }
                        .decodeSingle<CampeonatoClub>()
                } catch (e: Exception) {
                    val cupoTomado = e.message?.contains("campeonato_club_numero_cupo_key") == true
                    if (!cupoTomado || intento >= 3) throw e
                    Log.w(TAG, "El cupo $cupoLibre se tomó a la vez; se intenta con otro")
                }
            }

            Log.d(TAG, "Club inscrito: ${inscripcion.numeroOperacion}")
            Result.success(inscripcion)
        } catch (e: Exception) {
            Log.e(TAG, "Error al inscribir el club", e)
            val mensaje = when {
                e.message?.contains("campeonato_club_campeonato_academia_key") == true -> "Tu club ya está inscrito en este campeonato"
                e.message?.contains("campeonato_club_numero_cupo_key") == true -> "Ya no quedan cupos en este campeonato"
                else -> e.message ?: "No se pudo inscribir al club"
            }
            Result.failure(Exception(mensaje))
        }
    }

    // =====================================================================
    // 10.04 / 10.05 Acciones del organizador durante la inscripción
    // =====================================================================

    // Solo antes del cierre y nunca por debajo de los clubes ya inscritos
    suspend fun modificarCupos(campeonatoId: Long, cupos: Int, academiaId: String): Result<Unit> {
        return try {
            val campeonato = leerCampeonato(campeonatoId)
            val clubes = leerClubes(campeonatoId)
            validarOrganizador(campeonato, academiaId)

            if (campeonato.estado != EstadoCampeonato.INSCRIPCION || campeonato.inscripcionVencida()) {
                throw Exception("Los cupos solo se pueden cambiar antes del cierre de inscripción")
            }
            if (cupos !in listOf(4, 8, 16)) throw Exception("El número de clubes debe ser 4, 8 o 16")
            if (cupos < clubes.size || clubes.any { it.numeroCupo > cupos }) {
                throw Exception("No puede ser menor a los ${clubes.size} clubes ya inscritos")
            }
            if (cupos == campeonato.cupos) return Result.success(Unit)

            supabase.from("campeonato").update(buildJsonObject { put("cupos", cupos) }) {
                filter { eq("id", campeonatoId) }
            }

            notificarAdministradores(
                campeonatoId = campeonatoId,
                titulo = "${campeonato.nombre}: cambió el número de clubes",
                mensaje = "Ahora el campeonato es para $cupos clubes (antes ${campeonato.cupos}).",
                soloAcademias = clubes.map { it.academiaId }.toSet(),
                excluirAcademia = academiaId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al modificar los cupos", e)
            Result.failure(Exception(e.message ?: "No se pudo modificar el número de clubes"))
        }
    }

    // Solo antes del sorteo
    suspend fun cancelar(campeonatoId: Long, academiaId: String): Result<Unit> {
        return try {
            val campeonato = leerCampeonato(campeonatoId)
            validarOrganizador(campeonato, academiaId)

            val cancelado = supabase.from("campeonato")
                .update(buildJsonObject { put("estado", EstadoCampeonato.CANCELADO) }) {
                    filter {
                        eq("id", campeonatoId)
                        eq("estado", EstadoCampeonato.INSCRIPCION)
                    }
                    select()
                }
                .decodeList<Campeonato>()

            if (cancelado.isEmpty()) throw Exception("El campeonato solo se puede cancelar antes del sorteo")

            notificarAdministradores(
                campeonatoId = campeonatoId,
                titulo = "${campeonato.nombre} fue cancelado",
                mensaje = "El organizador canceló el campeonato.",
                soloAcademias = leerClubes(campeonatoId).map { it.academiaId }.toSet(),
                excluirAcademia = academiaId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al cancelar el campeonato", e)
            Result.failure(Exception(e.message ?: "No se pudo cancelar el campeonato"))
        }
    }

    // =====================================================================
    // 10.10 Sorteo
    // =====================================================================

    // =====================================================================
    // 10.15 Formar equipo del campeonato
    // =====================================================================

    // Jugadores del club que califican para la categoría, tengan equipo o no,
    // marcando los que ya están en el equipo del campeonato
    suspend fun getCandidatos(campeonatoId: Long, academiaId: String): Result<List<JugadorCandidato>> {
        return try {
            val campeonato = leerCampeonato(campeonatoId)
            val elegidos = leerPlantel(campeonatoId, academiaId).map { it.jugadorId }.toSet()
            val equipos = equiposDelClub(academiaId).associate { it.id to it.nombre }

            Result.success(
                jugadoresDelClub(academiaId)
                    .filter { calificaParaCategoria(it.perfil.fechaNacimiento, campeonato.categoria) }
                    .map { jugador ->
                        JugadorCandidato(
                            jugador = jugador,
                            equipoNombre = jugador.perfil.equipoId?.let { equipos[it] },
                            elegido = jugador.perfil.id in elegidos
                        )
                    }
                    .sortedWith(compareBy({ it.equipoNombre == null }, { it.equipoNombre }, { it.jugador.usuario.name }))
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error al listar los jugadores del club", e)
            Result.failure(Exception("No se pudieron cargar los jugadores del club"))
        }
    }

    // Guarda el equipo del campeonato: reemplaza a los jugadores vinculados. Se puede cambiar hasta el cierre.
    // El jugador sigue en su equipo de siempre. Para crear los partidos se usa el equipo
    // del club del que salen más jugadores (o cualquiera del club si ninguno tiene equipo).
    suspend fun guardarPlantel(campeonatoId: Long, academiaId: String, jugadorIds: List<String>): Result<Unit> {
        return try {
            val campeonato = leerCampeonato(campeonatoId)
            if (campeonato.estado != EstadoCampeonato.INSCRIPCION || campeonato.inscripcionVencida()) {
                throw Exception("La inscripción ya cerró: no se puede cambiar el equipo")
            }
            val ids = jugadorIds.distinct()
            if (ids.size < MIN_JUGADORES_CAMPEONATO) {
                throw Exception("Elige $MIN_JUGADORES_CAMPEONATO jugadores o más")
            }

            val habiles = jugadoresDelClub(academiaId)
                .filter { calificaParaCategoria(it.perfil.fechaNacimiento, campeonato.categoria) }
                .associateBy { it.perfil.id }
            if (ids.any { it !in habiles }) {
                throw Exception("Hay jugadores que no son de tu club o no califican para la categoría")
            }

            val equipos = equiposDelClub(academiaId)
            val equipoId = ids.mapNotNull { habiles[it]?.perfil?.equipoId }
                .filter { id -> equipos.any { it.id == id } }
                .groupingBy { it }.eachCount()
                .maxByOrNull { it.value }?.key
                ?: equipos.firstOrNull()?.id
                ?: throw Exception("Tu club necesita al menos un equipo registrado")

            supabase.from("campeonato_jugador").delete {
                filter {
                    eq("campeonato_id", campeonatoId)
                    eq("academia_id", academiaId)
                }
            }
            supabase.from("campeonato_jugador").insert(
                ids.map { CampeonatoJugador(campeonatoId = campeonatoId, academiaId = academiaId, jugadorId = it) }
            )
            supabase.from("campeonato_club").update(buildJsonObject { put("equipo_campeonato_id", equipoId) }) {
                filter {
                    eq("campeonato_id", campeonatoId)
                    eq("academia_id", academiaId)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al guardar el equipo del campeonato", e)
            Result.failure(Exception(e.message ?: "No se pudo guardar el equipo"))
        }
    }

    // 10.13 Jugadores que un club lleva al campeonato
    suspend fun getPlantel(campeonatoId: Long, academiaId: String): Result<List<JugadorConUsuario>> {
        return try {
            Result.success(jugadoresPorId(leerPlantel(campeonatoId, academiaId).map { it.jugadorId }))
        } catch (e: Exception) {
            Log.e(TAG, "Error al leer el equipo del campeonato", e)
            Result.failure(Exception("No se pudieron cargar los jugadores"))
        }
    }

    // Consola en vivo: si el partido es de un campeonato, devuelve por cada equipo del partido
    // los jugadores que su club lleva al campeonato. null = no es un partido de campeonato.
    suspend fun getPlantelesDePartido(partidoId: Long): Map<String, List<JugadorConUsuario>>? {
        return try {
            val llave = supabase.from("campeonato_llave")
                .select { filter { eq("partido_id", partidoId) } }
                .decodeList<CampeonatoLlave>()
                .firstOrNull() ?: return null
            val clubes = leerClubes(llave.campeonatoId)

            listOfNotNull(llave.academiaAId, llave.academiaBId).mapNotNull { academiaId ->
                val equipoId = clubes.firstOrNull { it.academiaId == academiaId }?.equipoCampeonatoId
                    ?: return@mapNotNull null
                equipoId to jugadoresPorId(leerPlantel(llave.campeonatoId, academiaId).map { it.jugadorId })
            }.toMap()
        } catch (e: Exception) {
            Log.e(TAG, "Error al leer los jugadores del partido de campeonato", e)
            null
        }
    }

    // Se hace una sola vez. El cambio de estado solo se aplica si el campeonato sigue
    // en INSCRIPCION: si otro celular ya sorteó, aquí no se vuelve a sortear.
    suspend fun sortear(campeonatoId: Long, academiaId: String): Result<Unit> {
        return try {
            val campeonato = leerCampeonato(campeonatoId)
            val clubes = leerClubes(campeonatoId)
            validarOrganizador(campeonato, academiaId)

            if (campeonato.estado != EstadoCampeonato.INSCRIPCION || campeonato.sorteadoEn != null) {
                throw Exception("El sorteo de este campeonato ya se realizó")
            }
            if (!campeonato.inscripcionVencida()) {
                throw Exception("El sorteo se habilita al cierre de la inscripción")
            }
            if (clubes.size < 2) {
                throw Exception("Se necesitan al menos 2 clubes inscritos para sortear")
            }

            val hoy = hoy()
            val iniciado = supabase.from("campeonato")
                .update(
                    buildJsonObject {
                        put("estado", EstadoCampeonato.EN_CURSO)
                        put("sorteado_en", instanteIso(System.currentTimeMillis()))
                        put("fecha_inicio", hoy)
                        put("fecha_fin", hoy)
                    }
                ) {
                    filter {
                        eq("id", campeonatoId)
                        eq("estado", EstadoCampeonato.INSCRIPCION)
                    }
                    select()
                }
                .decodeList<Campeonato>()

            val enCurso = iniciado.firstOrNull() ?: throw Exception("El sorteo de este campeonato ya se realizó")

            crearLlave(enCurso, clubes)

            notificarAdministradores(
                campeonatoId = campeonatoId,
                titulo = "${campeonato.nombre}: se sortearon las llaves",
                mensaje = "El campeonato inició. Revisa tu cruce en las llaves.",
                soloAcademias = clubes.map { it.academiaId }.toSet(),
                excluirAcademia = academiaId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al sortear el campeonato", e)
            Result.failure(Exception(e.message ?: "No se pudo realizar el sorteo"))
        }
    }

    // Al cierre: el club que formó su equipo con 11 jugadores o más queda confirmado y el resto sin equipo (W.O.).
    // Luego crea las rondas y los cruces con los clubes en orden aleatorio.
    // Si ya existen cruces no hace nada: la posición única en la BD impide una segunda llave.
    private suspend fun crearLlave(campeonato: Campeonato, clubes: List<CampeonatoClub>) {
        val campeonatoId = campeonato.id ?: return
        val cupos = campeonato.cupos ?: return

        val plantel = contarPlantel(campeonatoId)
        val (conEquipo, sinEquipo) = clubes.partition { club ->
            club.equipoCampeonatoId != null && (plantel[club.academiaId] ?: 0) >= MIN_JUGADORES_CAMPEONATO
        }
        marcarClubes(conEquipo, EstadoClubCampeonato.EQUIPO_CONFIRMADO)
        marcarClubes(sinEquipo, EstadoClubCampeonato.SIN_EQUIPO)

        if (leerLlaves(campeonatoId).isNotEmpty()) return

        // Rondas según los cupos: 4 -> semifinales, 8 -> cuartos, 16 -> octavos
        var fases = leerFases(campeonatoId)
        if (fases.isEmpty()) {
            supabase.from("fase_campeonato").insert(
                (1..LlaveCampeonato.rondas(cupos)).map { ronda ->
                    val (nombre, tipo) = LlaveCampeonato.fase(LlaveCampeonato.crucesEnRonda(cupos, ronda))
                    buildJsonObject {
                        put("campeonato_id", campeonatoId)
                        put("nombre", nombre)
                        put("tipo_fase", tipo)
                        put("orden", ronda)
                        put("estado", "PENDIENTE")
                    }
                }
            )
            fases = leerFases(campeonatoId)
        }
        val fasePorRonda = fases.mapNotNull { fase -> fase.id?.let { fase.orden to it } }.toMap()

        val sorteada = LlaveCampeonato.sortear(
            campeonatoId = campeonatoId,
            cupos = cupos,
            fasePorRonda = fasePorRonda,
            academiasSorteadas = clubes.map { it.academiaId }.shuffled()
        )
        // W.O. y pases directos de la primera ronda
        val resuelta = LlaveCampeonato.resolver(sorteada, conEquipo.map { it.academiaId }.toSet())

        supabase.from("campeonato_llave").insert(
            resuelta.map { llave ->
                buildJsonObject {
                    put("campeonato_id", llave.campeonatoId)
                    put("fase_id", llave.faseId)
                    put("ronda", llave.ronda)
                    put("posicion", llave.posicion)
                    putONull("academia_a_id", llave.academiaAId)
                    putONull("academia_b_id", llave.academiaBId)
                    putONull("ganador_academia_id", llave.ganadorAcademiaId)
                    put("estado", llave.estado)
                    putONull("definicion", llave.definicion)
                }
            }
        )
    }

    // =====================================================================
    // 10.12 Partidos del campeonato
    // =====================================================================

    // Inicia el partido de un cruce: arranca el reloj simulado y crea el partido.
    // Devuelve el id del partido, para abrir el marcador o la consola.
    suspend fun iniciarPartido(llaveId: String, academiaId: String): Result<Long> {
        return try {
            val llave = leerLlave(llaveId)
            val campeonato = leerCampeonato(llave.campeonatoId)
            validarOrganizador(campeonato, academiaId)

            if (campeonato.estado != EstadoCampeonato.EN_CURSO) throw Exception("El campeonato no está en curso")
            if (llave.academiaAId == null || llave.academiaBId == null) {
                throw Exception("Aún no se definen los dos clubes de este cruce")
            }

            // Solo arranca si el cruce sigue pendiente (evita iniciarlo dos veces)
            val iniciada = supabase.from("campeonato_llave")
                .update(
                    buildJsonObject {
                        put("estado", EstadoLlave.EN_JUEGO)
                        put("iniciado_en", instanteIso(System.currentTimeMillis()))
                    }
                ) {
                    filter {
                        eq("id", llaveId)
                        eq("estado", EstadoLlave.PENDIENTE)
                    }
                    select()
                }
                .decodeList<CampeonatoLlave>()

            val enJuego = iniciada.firstOrNull() ?: throw Exception("Este partido ya se inició")

            val partidoId = crearPartido(campeonato, leerClubes(llave.campeonatoId), enJuego)
            Result.success(partidoId)
        } catch (e: Exception) {
            Log.e(TAG, "Error al iniciar el partido", e)
            Result.failure(Exception(e.message ?: "No se pudo iniciar el partido"))
        }
    }

    // Partido oficial de la fase del cruce. El lado A juega de local y el B de visitante.
    private suspend fun crearPartido(
        campeonato: Campeonato,
        clubes: List<CampeonatoClub>,
        llave: CampeonatoLlave
    ): Long {
        val equipoA = clubes.firstOrNull { it.academiaId == llave.academiaAId }?.equipoCampeonatoId
        val equipoB = clubes.firstOrNull { it.academiaId == llave.academiaBId }?.equipoCampeonatoId
        if (equipoA == null || equipoB == null) throw Exception("Uno de los clubes no tiene equipo de campeonato confirmado")
        val sedeId = campeonato.sedeId ?: throw Exception("El campeonato no tiene sede")

        val ahora = Date()
        val partido = supabase.from("partido")
            .insert(
                buildJsonObject {
                    put("tipo_partido", "OFICIAL")
                    put("fase_id", llave.faseId)
                    put("sede_id", sedeId)
                    put("fecha", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(ahora))
                    put("hora", SimpleDateFormat("HH:mm:ss", Locale.US).format(ahora))
                    put("estado", "EN_CURSO")
                }
            ) {
                select()
            }
            .decodeSingle<Partido>()

        val partidoId = partido.id ?: throw Exception("No se pudo obtener el id del partido")

        supabase.from("partido_equipo").insert(
            listOf(
                buildJsonObject {
                    put("partido_id", partidoId)
                    put("equipo_id", equipoA)
                    put("condicion", CondicionEquipo.LOCAL.name)
                    put("goles", 0)
                },
                buildJsonObject {
                    put("partido_id", partidoId)
                    put("equipo_id", equipoB)
                    put("condicion", CondicionEquipo.VISITANTE.name)
                    put("goles", 0)
                }
            )
        )

        supabase.from("campeonato_llave").update(buildJsonObject { put("partido_id", partidoId) }) {
            filter { eq("id", llave.id ?: "") }
        }
        return partidoId
    }

    // Partido que terminó empatado: el organizador registra al ganador por penales
    suspend fun definirPorPenales(llaveId: String, ganadorAcademiaId: String, academiaId: String): Result<Unit> {
        return try {
            val llave = leerLlave(llaveId)
            val campeonato = leerCampeonato(llave.campeonatoId)
            validarOrganizador(campeonato, academiaId)

            if (ganadorAcademiaId != llave.academiaAId && ganadorAcademiaId != llave.academiaBId) {
                throw Exception("El ganador debe ser uno de los dos clubes del cruce")
            }

            val definida = supabase.from("campeonato_llave")
                .update(
                    buildJsonObject {
                        put("estado", EstadoLlave.FINALIZADO)
                        put("ganador_academia_id", ganadorAcademiaId)
                        put("definicion", DefinicionLlave.PENALES)
                    }
                ) {
                    filter {
                        eq("id", llaveId)
                        eq("estado", EstadoLlave.POR_PENALES)
                    }
                    select()
                }
                .decodeList<CampeonatoLlave>()

            if (definida.isEmpty()) throw Exception("Este partido no está a la espera de penales")

            sincronizar(campeonato, leerClubes(llave.campeonatoId), leerLlaves(llave.campeonatoId))
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al definir por penales", e)
            Result.failure(Exception(e.message ?: "No se pudo registrar el ganador"))
        }
    }

    // =====================================================================
    // Avance del campeonato
    // =====================================================================

    // Deja la llave al día. Se ejecuta al abrir un campeonato en curso, desde cualquier celular:
    //   A. Si el sorteo quedó a medias (sin cruces), crea la llave.
    //   B. Cierra los partidos cuyo tiempo simulado ya se cumplió y congela su marcador.
    //   C. Pasa a los ganadores a la siguiente ronda (y resuelve W.O. y pases directos).
    //   D. Si terminó la final, finaliza el campeonato.
    // Cada paso se puede repetir sin duplicar nada: si uno falla, la siguiente vez se completa.
    private suspend fun sincronizar(
        campeonato: Campeonato,
        clubes: List<CampeonatoClub>,
        llavesIniciales: List<CampeonatoLlave>
    ): List<CampeonatoLlave> {
        val campeonatoId = campeonato.id ?: return llavesIniciales
        var llaves = llavesIniciales
        var clubesAlDia = clubes

        // A. Llave pendiente de crear
        if (llaves.isEmpty()) {
            crearLlave(campeonato, clubes)
            llaves = leerLlaves(campeonatoId)
            clubesAlDia = leerClubes(campeonatoId)
        }

        // B. Partidos en juego
        val ahora = System.currentTimeMillis()
        var huboCambios = false
        llaves.filter { it.estado == EstadoLlave.EN_JUEGO }.forEach { llave ->
            // Si al iniciar no se llegó a crear el partido, se crea ahora
            val partidoId = llave.partidoId ?: crearPartido(campeonato, clubesAlDia, llave).also { huboCambios = true }
            if (RelojCampeonato.terminado(llave.iniciadoEn, ahora)) {
                cerrarPartido(llave, partidoId)
                huboCambios = true
            }
        }
        if (huboCambios) llaves = leerLlaves(campeonatoId)

        // C. Avance en la llave
        val conEquipo = clubesAlDia
            .filter { it.estado == EstadoClubCampeonato.EQUIPO_CONFIRMADO }
            .map { it.academiaId }
            .toSet()
        val resueltas = LlaveCampeonato.resolver(llaves, conEquipo)
        resueltas.forEach { nueva ->
            val anterior = llaves.firstOrNull { it.id == nueva.id }
            if (anterior != nueva && nueva.id != null) {
                supabase.from("campeonato_llave").update(
                    buildJsonObject {
                        putONull("academia_a_id", nueva.academiaAId)
                        putONull("academia_b_id", nueva.academiaBId)
                        putONull("ganador_academia_id", nueva.ganadorAcademiaId)
                        put("estado", nueva.estado)
                        putONull("definicion", nueva.definicion)
                    }
                ) {
                    filter { eq("id", nueva.id) }
                }
            }
        }
        llaves = resueltas
        actualizarFases(campeonatoId, llaves)

        // D. Fin del campeonato
        val final = llaves.maxByOrNull { it.ronda }
        if (final != null && final.estado == EstadoLlave.FINALIZADO) {
            val finalizado = supabase.from("campeonato")
                .update(
                    buildJsonObject {
                        put("estado", EstadoCampeonato.FINALIZADO)
                        putONull("campeon_academia_id", final.ganadorAcademiaId)
                        put("fecha_fin", hoy())
                    }
                ) {
                    filter {
                        eq("id", campeonatoId)
                        eq("estado", EstadoCampeonato.EN_CURSO)
                    }
                    select()
                }
                .decodeList<Campeonato>()

            // Solo avisa el celular que cerró el campeonato
            if (finalizado.isNotEmpty()) {
                val campeon = final.ganadorAcademiaId?.let { nombresAcademias()[it] }
                notificarAdministradores(
                    campeonatoId = campeonatoId,
                    titulo = "${campeonato.nombre} finalizó",
                    mensaje = if (campeon != null) "Campeón: $campeon. Ver las llaves." else "El campeonato terminó. Ver las llaves.",
                    soloAcademias = clubesAlDia.map { it.academiaId }.toSet(),
                    excluirAcademia = null
                )
            }
        }
        return llaves
    }

    // Congela el marcador del partido. Con ganador, el cruce termina; con empate, espera los penales.
    // Solo se aplica si el cruce sigue en juego, para no cerrarlo dos veces desde dos celulares.
    private suspend fun cerrarPartido(llave: CampeonatoLlave, partidoId: Long) {
        val filas = supabase.from("partido_equipo")
            .select { filter { eq("partido_id", partidoId) } }
            .decodeList<PartidoEquipo>()
        val (golesA, golesB) = golesDe(filas)

        supabase.from("campeonato_llave").update(
            buildJsonObject {
                put("goles_a", golesA)
                put("goles_b", golesB)
                if (golesA == golesB) {
                    put("estado", EstadoLlave.POR_PENALES)
                } else {
                    put("estado", EstadoLlave.FINALIZADO)
                    putONull("ganador_academia_id", if (golesA > golesB) llave.academiaAId else llave.academiaBId)
                    put("definicion", DefinicionLlave.JUGADO)
                }
            }
        ) {
            filter {
                eq("id", llave.id ?: "")
                eq("estado", EstadoLlave.EN_JUEGO)
            }
        }

        supabase.from("partido").update(buildJsonObject { put("estado", "FINALIZADO") }) {
            filter { eq("id", partidoId) }
        }
    }

    // Estado de cada ronda según sus cruces
    private suspend fun actualizarFases(campeonatoId: Long, llaves: List<CampeonatoLlave>) {
        val fases = leerFases(campeonatoId)
        llaves.groupBy { it.faseId }.forEach { (faseId, cruces) ->
            val estado = when {
                cruces.all { it.estado == EstadoLlave.FINALIZADO } -> "FINALIZADA"
                cruces.any { it.estado != EstadoLlave.PENDIENTE || (it.academiaAId != null && it.academiaBId != null) } -> "EN_CURSO"
                else -> "PENDIENTE"
            }
            if (fases.firstOrNull { it.id == faseId }?.estado != estado) {
                supabase.from("fase_campeonato").update(buildJsonObject { put("estado", estado) }) {
                    filter { eq("id", faseId) }
                }
            }
        }
    }

    // =====================================================================
    // Apoyo
    // =====================================================================

    private suspend fun leerCampeonato(campeonatoId: Long): Campeonato {
        return supabase.from("campeonato")
            .select { filter { eq("id", campeonatoId) } }
            .decodeList<Campeonato>()
            .firstOrNull { it.academiaOrganizadoraId != null }
            ?: throw Exception("No se encontró el campeonato")
    }

    private suspend fun leerClubes(campeonatoId: Long): List<CampeonatoClub> {
        return supabase.from("campeonato_club")
            .select { filter { eq("campeonato_id", campeonatoId) } }
            .decodeList<CampeonatoClub>()
    }

    private suspend fun leerLlaves(campeonatoId: Long): List<CampeonatoLlave> {
        return supabase.from("campeonato_llave")
            .select { filter { eq("campeonato_id", campeonatoId) } }
            .decodeList<CampeonatoLlave>()
    }

    private suspend fun leerLlave(llaveId: String): CampeonatoLlave {
        return supabase.from("campeonato_llave")
            .select { filter { eq("id", llaveId) } }
            .decodeList<CampeonatoLlave>()
            .firstOrNull()
            ?: throw Exception("No se encontró el cruce")
    }

    private suspend fun leerFases(campeonatoId: Long): List<FaseCampeonato> {
        return supabase.from("fase_campeonato")
            .select { filter { eq("campeonato_id", campeonatoId) } }
            .decodeList<FaseCampeonato>()
    }

    private suspend fun nombresAcademias(): Map<String, String> {
        return supabase.from("academias")
            .select()
            .decodeList<Academia>()
            .associate { it.id to it.nombre }
    }

    // Cantidad de jugadores que cada club vinculó al campeonato, por club
    private suspend fun contarPlantel(campeonatoId: Long): Map<String, Int> {
        return supabase.from("campeonato_jugador")
            .select(Columns.list("academia_id")) { filter { eq("campeonato_id", campeonatoId) } }
            .decodeList<ClubDeJugador>()
            .groupingBy { it.academiaId }
            .eachCount()
    }

    private suspend fun leerPlantel(campeonatoId: Long, academiaId: String): List<CampeonatoJugador> {
        return supabase.from("campeonato_jugador")
            .select {
                filter {
                    eq("campeonato_id", campeonatoId)
                    eq("academia_id", academiaId)
                }
            }
            .decodeList<CampeonatoJugador>()
    }

    private suspend fun equiposDelClub(academiaId: String): List<Equipo> {
        return supabase.from("equipos")
            .select { filter { eq("academia_id", academiaId) } }
            .decodeList<Equipo>()
    }

    // Jugadores activos del club, tengan equipo o no
    private suspend fun jugadoresDelClub(academiaId: String): List<JugadorConUsuario> {
        val usuarios = supabase.from("usuarios")
            .select { filter { eq("academia_id", academiaId) } }
            .decodeList<Usuarios>()
            .filter { it.estado }
        return conPerfil(usuarios)
    }

    private suspend fun jugadoresPorId(ids: List<String>): List<JugadorConUsuario> {
        if (ids.isEmpty()) return emptyList()
        val usuarios = supabase.from("usuarios")
            .select { filter { isIn("id", ids) } }
            .decodeList<Usuarios>()
        return conPerfil(usuarios).sortedBy { it.usuario.name }
    }

    // Deja solo a los usuarios que tienen ficha de jugador
    private suspend fun conPerfil(usuarios: List<Usuarios>): List<JugadorConUsuario> {
        if (usuarios.isEmpty()) return emptyList()
        val perfiles = supabase.from("jugadores")
            .select { filter { isIn("id", usuarios.map { it.id }) } }
            .decodeList<JugadorPerfil>()
            .associateBy { it.id }
        return usuarios.mapNotNull { usuario ->
            perfiles[usuario.id]?.let { JugadorConUsuario(usuario = usuario, perfil = it) }
        }
    }

    private suspend fun marcarClubes(clubes: List<CampeonatoClub>, estado: String) {
        val ids = clubes.filter { it.estado != estado }.mapNotNull { it.id }
        if (ids.isEmpty()) return
        supabase.from("campeonato_club").update(buildJsonObject { put("estado", estado) }) {
            filter { isIn("id", ids) }
        }
    }

    private fun validarOrganizador(campeonato: Campeonato, academiaId: String) {
        if (campeonato.academiaOrganizadoraId != academiaId) {
            throw Exception("Solo el club organizador puede realizar esta acción")
        }
    }

    // Goles del lado A (local) y del lado B (visitante)
    private fun golesDe(filas: List<PartidoEquipo>): Pair<Int, Int> {
        val golesA = filas.firstOrNull { it.condicion == CondicionEquipo.LOCAL }?.goles ?: 0
        val golesB = filas.firstOrNull { it.condicion == CondicionEquipo.VISITANTE }?.goles ?: 0
        return golesA to golesB
    }

    private fun hoy(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun JsonObjectBuilder.putONull(clave: String, valor: String?) {
        if (valor == null) put(clave, JsonNull) else put(clave, valor)
    }

    // Aviso (2.05 / 10.06) a los administradores de los clubes: a todos, o solo a los indicados
    private suspend fun notificarAdministradores(
        campeonatoId: Long,
        titulo: String,
        mensaje: String,
        soloAcademias: Set<String>?,
        excluirAcademia: String?
    ) {
        try {
            val administradores = supabase.from("usuarios")
                .select(Columns.list("id", "academia_id")) {
                    filter { eq("role", "ADM") }
                }
                .decodeList<AdminAcademia>()

            val notificaciones = administradores
                .filter { admin ->
                    admin.academiaId != null &&
                            admin.academiaId != excluirAcademia &&
                            (soloAcademias == null || admin.academiaId in soloAcademias)
                }
                .map { admin ->
                    Notificacion(
                        usuarioId = admin.id,
                        tipo = "CAMPEONATO",
                        titulo = titulo,
                        mensaje = mensaje,
                        referenciaId = campeonatoId.toString()
                    )
                }

            NotificacionRepository.crearNotificaciones(notificaciones)
        } catch (e: Exception) {
            Log.e(TAG, "No se pudieron crear los avisos del campeonato", e)
        }
    }
}
