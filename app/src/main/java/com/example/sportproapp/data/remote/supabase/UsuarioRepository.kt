package com.example.sportproapp.data.remote.supabase

import PadrePerfil
import com.example.sportproapp.data.model.Academia
import com.example.sportproapp.data.model.AdminPerfil
import com.example.sportproapp.data.model.Equipo
import com.example.sportproapp.data.model.EntrenadorPerfil
import com.example.sportproapp.data.model.SolicitudEntrenador
import com.example.sportproapp.data.model.SolicitudEntrenadorDetalle
import com.example.sportproapp.data.model.JugadorConUsuario
import com.example.sportproapp.data.model.JugadorPerfil
import com.example.sportproapp.data.model.PadreConUsuario
import com.example.sportproapp.data.model.Usuarios
import com.example.sportproapp.data.remote.supabase
import com.google.firebase.auth.FirebaseAuth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

object UsuarioRepository {

    private val auth = FirebaseAuth.getInstance()
    private const val PLAYER_PHOTOS_BUCKET = "jugadores-fotos"

    suspend fun registerUser(name: String, email: String, password: String, academiaId: String): Result<Unit> {
        return try {
            val authResult = auth.createUserWithEmailAndPassword(email, password).await()
            val uid = authResult.user?.uid ?: throw Exception("User ID es nulo")

            val nuevoUsuario = Usuarios(
                id = uid,
                name = name,
                email = email,
                phone = "999999999",
                role = "PENDIENTE",
                academiaId = academiaId
            )
            supabase.from("usuarios").insert(nuevoUsuario)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateUserRole(userId: String, roleCode: String): Result<Unit> {
        return try {
            supabase.from("usuarios").update({
                set("role", roleCode)
            }) {
                filter {
                    eq("id", userId)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUser(userId: String): Result<Usuarios> {
        return try {
            val usuario = supabase.from("usuarios")
                .select {
                    filter {
                        eq("id", userId)
                    }
                }
                .decodeSingle<Usuarios>()

            Result.success(usuario)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun savePlayerProfile(perfil: JugadorPerfil): Result<Unit> {
        return try {
            supabase.from("jugadores").insert(perfil)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadPlayerPhoto(
        playerId: String,
        imageBytes: ByteArray,
        contentType: String,
        extension: String
    ): Result<String> {
        return try {
            val path = "$playerId/${UUID.randomUUID()}.$extension"
            val bucket = supabase.storage.from(PLAYER_PHOTOS_BUCKET)
            bucket.upload(path, imageBytes) {
                this.contentType = ContentType.parse(contentType)
            }
            Result.success(bucket.publicUrl(path))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateLinkingCode(userId: String, code: String): Result<Unit> {
        return try {
            supabase.from("jugadores").update({
                set("codigo_vinculacion", code)
                set("estado_vinculacion", "PENDIENTE")
            }) {
                filter {
                    eq("id", userId)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getPlayerProfile(userId: String): Result<JugadorPerfil> {
        return try {
            val perfil = supabase.from("jugadores")
                .select {
                    filter {
                        eq("id", userId)
                    }
                }
                .decodeSingle<JugadorPerfil>()
            Result.success(perfil)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- OBTENER JUGADOR CON DATOS BASE DE USUARIO (Nombre, Teléfono, Email) ---
    suspend fun getJugadorConUsuario(userId: String): Result<JugadorConUsuario> = coroutineScope {
        try {
            val usuarioDeferred = async { getUser(userId).getOrThrow() }
            val perfilDeferred = async { getPlayerProfile(userId).getOrThrow() }

            val usuario = usuarioDeferred.await()
            val perfil = perfilDeferred.await()

            Result.success(JugadorConUsuario(usuario = usuario, perfil = perfil))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun vincularJugadorPorCodigo(idPadre: String, codigoIngresado: String): Result<String> {
        return try {
            val codigoLimpio = codigoIngresado.trim().uppercase()

            val jugadores = supabase.from("jugadores")
                .select {
                    filter {
                        eq("codigo_vinculacion", codigoLimpio)
                    }
                }
                .decodeList<JugadorPerfil>()

            val jugador = jugadores.firstOrNull()
                ?: return Result.failure(Exception("El código ingresado no existe o es incorrecto."))

            supabase.from("jugadores").update({
                set("apoderado_id", idPadre)
                set("estado_vinculacion", "VINCULADO")
            }) {
                filter {
                    eq("id", jugador.id)
                }
            }

            Result.success(jugador.id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMisRepresentados(idPadre: String): Result<List<JugadorPerfil>> {
        return try {
            val lista = supabase.from("jugadores")
                .select {
                    filter {
                        eq("apoderado_id", idPadre)
                    }
                }
                .decodeList<JugadorPerfil>()
            Result.success(lista)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- OBTENER LISTA DE REPRESENTADOS CON SUS DATOS PERSONALES DE USUARIO ---
    suspend fun getMisRepresentadosConUsuario(idPadre: String): Result<List<JugadorConUsuario>> {
        return try {
            val representados = getMisRepresentados(idPadre).getOrThrow()
            val listaCompleta = representados.mapNotNull { perfilJugador ->
                val usuarioData = getUser(perfilJugador.id).getOrNull()
                if (usuarioData != null) {
                    JugadorConUsuario(usuario = usuarioData, perfil = perfilJugador)
                } else null
            }
            Result.success(listaCompleta)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getJugadoresSinEquipoConUsuario(): Result<List<JugadorConUsuario>> {
        return try {
            val sinEquipo = getJugadoresSinEquipo().getOrThrow()
            val listaCompleta = sinEquipo.mapNotNull { perfilJugador ->
                val usuarioData = getUser(perfilJugador.id).getOrNull()
                if(usuarioData != null){
                    JugadorConUsuario(usuario = usuarioData, perfil = perfilJugador)
                } else null
            }
            Result.success(listaCompleta)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getJugadoresSinEquipo(): Result<List<JugadorPerfil>> {
        return try {
            val lista = supabase.from("jugadores")
                .select {
                    filter {
                        exact("equipo_id",null)
                    }
                }
                .decodeList<JugadorPerfil>()
            Result.success(lista)
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    suspend fun getJugadoresConEquipoConUsuario(equipoId: String): Result<List<JugadorConUsuario>> {
        return try {
            val conEquipo = getJugadoresConEquipo(equipoId).getOrThrow()
            val listaCompleta = conEquipo.mapNotNull { perfilJugador ->
                val usuarioData = getUser(perfilJugador.id).getOrNull()
                if(usuarioData != null){
                    JugadorConUsuario(usuario = usuarioData, perfil = perfilJugador)
                } else null
            }
            Result.success(listaCompleta)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getJugadoresConEquipo(equipoId: String): Result<List<JugadorPerfil>> {
        return try {
            val lista = supabase.from("jugadores")
                .select {
                    filter {
                        eq("equipo_id",equipoId)
                    }
                }
                .decodeList<JugadorPerfil>()
            Result.success(lista)
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    suspend fun saveParentProfile(idPadre: String, direccion: String): Result<Unit> {
        return try {
            supabase.from("apoderados").upsert(
                PadrePerfil(
                    id = idPadre,
                    direccion = direccion.trim()
                )
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getParentProfile(idPadre: String): Result<PadrePerfil> {
        return try {
            val perfil = supabase.from("apoderados")
                .select {
                    filter {
                        eq("id", idPadre)
                    }
                }
                .decodeSingle<PadrePerfil>()
            Result.success(perfil)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- OBTENER APODERADO CON DATOS BASE DE USUARIO (Nombre, Teléfono, Dirección) ---
    suspend fun getPadreConUsuario(idPadre: String): Result<PadreConUsuario> = coroutineScope {
        try {
            val usuarioDeferred = async { getUser(idPadre).getOrThrow() }
            val perfilDeferred = async { getParentProfile(idPadre).getOrThrow() }

            val usuario = usuarioDeferred.await()
            val perfil = perfilDeferred.await()

            Result.success(PadreConUsuario(usuario = usuario, perfil = perfil))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    suspend fun saveAdminProfile(idAdmin: String, academiaId: String, cargo: String): Result<Unit> {
        return try {
            supabase.from("administradores").upsert(
                AdminPerfil(
                    id = idAdmin,
                    academiaId = academiaId.trim(),
                    cargo = cargo.trim()
                )
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAdminProfile(idAdmin: String): Result<AdminPerfil> {
        return try {
            val perfil = supabase.from("administradores")
                .select {
                    filter {
                        eq("id", idAdmin)
                    }
                }
                .decodeSingle<AdminPerfil>()
            Result.success(perfil)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveCoachProfile(perfil: EntrenadorPerfil): Result<Unit> {
        return try {
            supabase.from("entrenadores_dt").upsert(perfil)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCoachProfile(idEntrenador: String): Result<EntrenadorPerfil?> {
        return try {
            val perfil = supabase.from("entrenadores_dt")
                .select {
                    filter {
                        eq("id", idEntrenador)
                    }
                }
                .decodeList<EntrenadorPerfil>()
                .firstOrNull()
            Result.success(perfil)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun solicitarEquipoEntrenador(
        entrenadorId: String,
        equipoId: String,
        licenciaNumero: String
    ): Result<String> {
        return try {
            val usuario = getUser(entrenadorId).getOrThrow()
            val equipo = supabase.from("equipos")
                .select {
                    filter { eq("id", equipoId) }
                }
                .decodeList<Equipo>()
                .firstOrNull()
                ?: throw Exception("No se encontró el equipo seleccionado")

            if (usuario.academiaId.isNullOrBlank() || usuario.academiaId != equipo.academiaId) {
                throw Exception("El equipo debe pertenecer a tu academia")
            }

            val solicitudPendiente = supabase.from("solicitudes_entrenador")
                .select {
                    filter {
                        eq("entrenador_id", entrenadorId)
                        eq("estado", "PENDIENTE")
                    }
                }
                .decodeList<SolicitudEntrenador>()
                .firstOrNull()

            if (solicitudPendiente != null) {
                throw Exception("Ya tienes una solicitud de equipo pendiente de aprobación")
            }

            val solicitud = supabase.from("solicitudes_entrenador")
                .insert(
                    SolicitudEntrenador(
                        entrenadorId = entrenadorId,
                        equipoId = equipoId,
                        licenciaNumero = licenciaNumero.trim()
                    )
                ) {
                    select()
                }
                .decodeSingle<SolicitudEntrenador>()

            Result.success(solicitud.id ?: throw Exception("No se pudo obtener el ID de la solicitud"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getSolicitudEntrenadorEstado(entrenadorId: String): Result<String?> {
        return try {
            val solicitudes = supabase.from("solicitudes_entrenador")
                .select {
                    filter { eq("entrenador_id", entrenadorId) }
                }
                .decodeList<SolicitudEntrenador>()

            Result.success(
                solicitudes.maxByOrNull { it.createdAt.orEmpty() }?.estado
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getSolicitudEntrenadorDetalle(solicitudId: String): Result<SolicitudEntrenadorDetalle> {
        return try {
            val solicitud = supabase.from("solicitudes_entrenador")
                .select {
                    filter { eq("id", solicitudId) }
                }
                .decodeList<SolicitudEntrenador>()
                .firstOrNull()
                ?: throw Exception("No se encontró la solicitud de entrenador")

            val usuario = getUser(solicitud.entrenadorId).getOrThrow()
            val equipo = supabase.from("equipos")
                .select {
                    filter { eq("id", solicitud.equipoId) }
                }
                .decodeList<Equipo>()
                .firstOrNull()
                ?: throw Exception("No se encontró el equipo solicitado")

            Result.success(
                SolicitudEntrenadorDetalle(
                    solicitud = solicitud,
                    entrenadorNombre = usuario.name,
                    equipoNombre = "${equipo.nombre} · ${equipo.categoria}"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resolverSolicitudEntrenador(
        solicitudId: String,
        administradorId: String,
        aprobar: Boolean
    ): Result<Unit> {
        return try {
            val solicitud = supabase.from("solicitudes_entrenador")
                .select {
                    filter { eq("id", solicitudId) }
                }
                .decodeList<SolicitudEntrenador>()
                .firstOrNull()
                ?: throw Exception("No se encontró la solicitud")

            if (solicitud.estado != "PENDIENTE") {
                throw Exception("Esta solicitud ya fue resuelta")
            }

            val equipo = supabase.from("equipos")
                .select {
                    filter { eq("id", solicitud.equipoId) }
                }
                .decodeList<Equipo>()
                .firstOrNull()
                ?: throw Exception("No se encontró el equipo solicitado")

            val admin = getAdminProfile(administradorId).getOrThrow()
            if (admin.academiaId != equipo.academiaId) {
                throw Exception("Solo un administrador de la academia del equipo puede resolver esta solicitud")
            }

            val estado = if (aprobar) "APROBADA" else "RECHAZADA"
            val filasActualizadas = supabase.from("solicitudes_entrenador")
                .update(
                    buildJsonObject {
                        put("estado", estado)
                        put("decidido_por", administradorId)
                    }
                ) {
                    filter {
                        eq("id", solicitudId)
                        eq("estado", "PENDIENTE")
                    }
                    select()
                }
                .decodeList<SolicitudEntrenador>()

            if (filasActualizadas.isEmpty()) {
                throw Exception("Esta solicitud ya fue resuelta por otro administrador")
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Agrega este método dentro de UsuarioRepository.kt
    suspend fun getAcademias(): Result<List<Academia>> {
        return try {
            val lista = supabase.from("academias")
                .select()
                .decodeList<Academia>()
            Result.success(lista)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- ACTUALIZAR EL EQUIPO DE UN JUGADOR ---
    suspend fun assignPlayerToTeam(playerId: String, teamId: String): Result<Unit> {
        return try {
            supabase.from("jugadores").update({
                set("equipo_id", teamId)
            }) {
                filter {
                    eq("id", playerId)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}