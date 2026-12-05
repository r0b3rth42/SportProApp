package com.example.sportproapp.data.remote.supabase

import android.util.Log
import com.example.sportproapp.data.local.LocalCacheStore
import com.example.sportproapp.data.model.ComentarioConAutor
import com.example.sportproapp.data.model.ComentarioLike
import com.example.sportproapp.data.model.ComentarioLikeInsert
import com.example.sportproapp.data.model.Equipo
import com.example.sportproapp.data.model.MiembroComunidad
import com.example.sportproapp.data.model.Publicacion
import com.example.sportproapp.data.model.PublicacionComentario
import com.example.sportproapp.data.model.PublicacionComentarioInsert
import com.example.sportproapp.data.model.PublicacionConAutor
import com.example.sportproapp.data.model.PublicacionInsert
import com.example.sportproapp.data.model.PublicacionLike
import com.example.sportproapp.data.model.PublicacionLikeInsert
import com.example.sportproapp.data.model.Usuarios
import com.example.sportproapp.data.remote.supabase
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object PublicacionRepository {

    private const val TAG = "PublicacionRepository"

    // --- OBTENER ACADEMIA_ID DEL USUARIO DE FORMA ROBUSTA ---
    suspend fun obtenerAcademiaIdDelUsuario(userId: String): String {
        return try {
            // 1. Probar campo directo academia_id en la tabla usuarios
            val usuario = UsuarioRepository.getUser(userId).getOrNull()
            if (usuario?.academiaId != null && usuario.academiaId.isNotBlank()) {
                return usuario.academiaId
            }

            // 2. Probar si es Admin
            val adminPerfil = UsuarioRepository.getAdminProfile(userId).getOrNull()
            if (adminPerfil != null && adminPerfil.academiaId.isNotBlank()) {
                return adminPerfil.academiaId
            }

            // 3. Probar si es Jugador (obtener equipo -> academia_id)
            val jugadorPerfil = UsuarioRepository.getPlayerProfile(userId).getOrNull()
            if (jugadorPerfil != null && !jugadorPerfil.equipoId.isNullOrBlank()) {
                val equipos = supabase.from("equipos").select {
                    filter { eq("id", jugadorPerfil.equipoId) }
                }.decodeList<Equipo>()
                val acadId = equipos.firstOrNull()?.academiaId
                if (!acadId.isNullOrBlank()) return acadId
            }

            // 4. Fallback: Obtener la primera academia registrada
            val academias = UsuarioRepository.getAcademias().getOrNull()
            academias?.firstOrNull()?.id ?: ""
        } catch (e: Exception) {
            Log.e(TAG, "Error resolviendo academiaId: ${e.message}", e)
            val academias = UsuarioRepository.getAcademias().getOrNull()
            academias?.firstOrNull()?.id ?: ""
        }
    }

    // --- OBTENER EL NOMBRE DE LA ACADEMIA PARA LA CABECERA ---
    suspend fun obtenerNombreAcademia(academiaId: String): String {
        return try {
            LocalCacheStore.getOrFetch(
                cacheKey = "academia:nombre:$academiaId",
                decode = { Json.decodeFromString<String>(it) },
                encode = { Json.encodeToString(it) }
            ) {
                val academias = supabase.from("academias").select {
                    filter { eq("id", academiaId) }
                }.decodeList<com.example.sportproapp.data.model.Academia>()
                academias.firstOrNull()?.nombre?.ifBlank { "Mi Club" } ?: "Mi Club"
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error al obtener nombre de academia: ${e.message}", e)
            "Mi Club"
        }
    }

    // --- OBTENER ÚNICAMENTE PUBLICACIONES APROBADAS PARA EL MURO PÚBLICO ---
    suspend fun getPublicacionesAprobadas(
        academiaId: String,
        usuarioActualId: String,
        equipoId: String? = null,
        filtro: String = "Todos"
    ): Result<List<PublicacionConAutor>> = coroutineScope {
        try {
            val cacheKey = "publicaciones:feed:$academiaId:$usuarioActualId:${equipoId.orEmpty()}:$filtro"
            val publicaciones = LocalCacheStore.getOrFetch(
                cacheKey = cacheKey,
                decode = { Json.decodeFromString<List<PublicacionConAutor>>(it) },
                encode = { Json.encodeToString(it) }
            ) {
                val query = supabase.from("publicaciones")
                    .select {
                        filter {
                            eq("academia_id", academiaId)
                            eq("estado", "APROBADO")
                            when (filtro) {
                                "Mi equipo" -> {
                                    if (!equipoId.isNullOrBlank()) {
                                        eq("equipo_id", equipoId)
                                    } else {
                                        eq("tipo", "MI_EQUIPO")
                                    }
                                }
                                "Anuncios" -> eq("tipo", "ANUNCIO")
                            }
                        }
                    }
                val ordenadas = query.decodeList<Publicacion>().sortedByDescending { it.createdAt }
                ordenadas.map { pub ->
                    val autorRes = UsuarioRepository.getUser(pub.autorId).getOrNull()
                    val isLiked = checkIsLikedByUser(pub.id ?: "", usuarioActualId)

                    PublicacionConAutor(
                        publicacion = pub,
                        autorNombre = autorRes?.name?.ifBlank { "Usuario" } ?: "Usuario",
                        autorRol = mapRolToNombre(autorRes?.role ?: "JUG"),
                        autorAvatarUrl = null,
                        isLikedByCurrentUser = isLiked,
                        tiempoRelativo = calcularTiempoRelativo(pub.createdAt),
                        fechaHoraFormateada = formatearFechaHoraCompleta(pub.updatedAt ?: pub.createdAt)
                    )
            }
            }
            Result.success(publicaciones)
        } catch (e: Exception) {
            Log.e(TAG, "Error al obtener publicaciones aprobadas: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- OBTENER PUBLICACIONES PENDIENTES DE APROBACIÓN (EXCLUSIVO PARA ROL ADM) ---
    suspend fun getPublicacionesPendientes(
        academiaId: String,
        usuarioActualId: String
    ): Result<List<PublicacionConAutor>> {
        return try {
            val publicaciones = LocalCacheStore.getOrFetch(
                cacheKey = "publicaciones:pendientes:$academiaId:$usuarioActualId",
                decode = { Json.decodeFromString<List<PublicacionConAutor>>(it) },
                encode = { Json.encodeToString(it) }
            ) {
                val publicacionesRaw = supabase.from("publicaciones")
                    .select {
                        filter {
                            eq("academia_id", academiaId)
                            eq("estado", "PENDIENTE")
                        }
                    }
                    .decodeList<Publicacion>()

                publicacionesRaw.map { pub ->
                    val autorRes = UsuarioRepository.getUser(pub.autorId).getOrNull()
                    PublicacionConAutor(
                        publicacion = pub,
                        autorNombre = autorRes?.name?.ifBlank { "Usuario" } ?: "Usuario",
                        autorRol = mapRolToNombre(autorRes?.role ?: "JUG"),
                        tiempoRelativo = calcularTiempoRelativo(pub.createdAt),
                        fechaHoraFormateada = formatearFechaHoraCompleta(pub.updatedAt ?: pub.createdAt)
                    )
                }
            }
            Result.success(publicaciones)
        } catch (e: Exception) {
            Log.e(TAG, "Error al obtener publicaciones pendientes: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- OBTENER PUBLICACIONES DEL PROPIO USUARIO CON CAMBIOS SOLICITADOS ---
    suspend fun getMisPublicacionesConCambiosSolicitados(
        academiaId: String,
        usuarioId: String
    ): Result<List<PublicacionConAutor>> {
        return try {
            val publicaciones = LocalCacheStore.getOrFetch(
                cacheKey = "publicaciones:cambios:$academiaId:$usuarioId",
                decode = { Json.decodeFromString<List<PublicacionConAutor>>(it) },
                encode = { Json.encodeToString(it) }
            ) {
                val publicacionesRaw = supabase.from("publicaciones")
                    .select {
                        filter {
                            eq("academia_id", academiaId)
                            eq("autor_id", usuarioId)
                            eq("estado", "CAMBIOS_SOLICITADOS")
                        }
                    }
                    .decodeList<Publicacion>()

                publicacionesRaw.map { pub ->
                    val autorRes = UsuarioRepository.getUser(pub.autorId).getOrNull()
                    PublicacionConAutor(
                        publicacion = pub,
                        autorNombre = autorRes?.name?.ifBlank { "Usuario" } ?: "Usuario",
                        autorRol = mapRolToNombre(autorRes?.role ?: "JUG"),
                        tiempoRelativo = calcularTiempoRelativo(pub.createdAt),
                        fechaHoraFormateada = formatearFechaHoraCompleta(pub.updatedAt ?: pub.createdAt)
                    )
                }
            }
            Result.success(publicaciones)
        } catch (e: Exception) {
            Log.e(TAG, "Error al obtener mis publicaciones con cambios solicitados: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- OBTENER PUBLICACIÓN POR ID ---
    suspend fun getPublicacionPorId(
        publicacionId: String,
        usuarioActualId: String
    ): Result<PublicacionConAutor> {
        return try {
            val pubConAutor = LocalCacheStore.getOrFetch(
                cacheKey = "publicacion:detalle:$publicacionId:$usuarioActualId",
                decode = { Json.decodeFromString<PublicacionConAutor>(it) },
                encode = { Json.encodeToString(it) }
            ) {
                val pub = supabase.from("publicaciones")
                    .select { filter { eq("id", publicacionId) } }
                    .decodeSingle<Publicacion>()
                val autorRes = UsuarioRepository.getUser(pub.autorId).getOrNull()
                val isLiked = checkIsLikedByUser(pub.id ?: "", usuarioActualId)

                PublicacionConAutor(
                    publicacion = pub,
                    autorNombre = autorRes?.name?.ifBlank { "Usuario" } ?: "Usuario",
                    autorRol = mapRolToNombre(autorRes?.role ?: "JUG"),
                    isLikedByCurrentUser = isLiked,
                    tiempoRelativo = calcularTiempoRelativo(pub.createdAt),
                    fechaHoraFormateada = formatearFechaHoraCompleta(pub.updatedAt ?: pub.createdAt)
                )
            }
            Result.success(pubConAutor)
        } catch (e: Exception) {
            Log.e(TAG, "Error al obtener publicación $publicacionId: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- CREAR NUEVA PUBLICACIÓN (NACE EN ESTADO PENDIENTE - VERSIÓN 1) ---
    suspend fun crearPublicacion(
        academiaId: String,
        autorId: String,
        contenido: String,
        tipo: String = "GENERAL",
        equipoId: String? = null,
        imagenUrl: String? = null
    ): Result<Unit> {
        return try {
            val pubInsert = PublicacionInsert(
                academiaId = academiaId,
                autorId = autorId,
                contenido = contenido,
                tipo = tipo,
                equipoId = equipoId,
                imagenUrl = imagenUrl,
                estado = "PENDIENTE",
                versionInfo = "Versión 1"
            )

            supabase.from("publicaciones").insert(pubInsert)
            invalidarListasPendientes(academiaId)
            Log.d(TAG, "Publicación creada en estado PENDIENTE")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error crítico al insertar publicación en Supabase: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- EDITAR Y REENVIAR PUBLICACIÓN (INCREMENTA VERSIÓN Y PASA A PENDIENTE) ---
    suspend fun editarYReenviarPublicacion(
        publicacionId: String,
        nuevoContenido: String
    ): Result<Unit> {
        return try {
            val currentPub = supabase.from("publicaciones").select {
                filter { eq("id", publicacionId) }
            }.decodeSingle<Publicacion>()

            val verActual = currentPub.versionInfo?.filter { it.isDigit() }?.toIntOrNull() ?: 1
            val siguienteVersion = "Versión ${verActual + 1}"

            supabase.from("publicaciones").update({
                set("estado", "PENDIENTE")
                set("contenido", nuevoContenido)
                set("version_info", siguienteVersion)
            }) {
                filter {
                    eq("id", publicacionId)
                }
            }
            invalidarCachesPublicacion(publicacionId, currentPub.academiaId)
            Log.d(TAG, "Publicación actualizada a $siguienteVersion y re-enviada a revisión")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al editar y reenviar publicación: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- APROBAR Y PUBLICAR PUBLICACIÓN (EXCLUSIVO ADMIN) ---
    suspend fun aprobarYPublicar(
        publicacionId: String,
        textoOficial: String,
        notasInternas: String? = null
    ): Result<Unit> {
        return try {
            supabase.from("publicaciones").update({
                set("estado", "APROBADO")
                set("contenido", textoOficial)
                if (notasInternas != null) set("notas_internas", notasInternas)
            }) {
                filter {
                    eq("id", publicacionId)
                }
            }
            invalidarCachesPublicacion(publicacionId)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al aprobar publicación: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- SOLICITAR CAMBIOS (EXCLUSIVO ADMIN) ---
    suspend fun solicitarCambios(
        publicacionId: String,
        textoOficial: String,
        notasInternas: String
    ): Result<Unit> {
        return try {
            supabase.from("publicaciones").update({
                set("estado", "CAMBIOS_SOLICITADOS")
                set("contenido", textoOficial)
                set("notas_internas", notasInternas)
            }) {
                filter {
                    eq("id", publicacionId)
                }
            }
            invalidarCachesPublicacion(publicacionId)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al solicitar cambios: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- RECHAZAR PUBLICACIÓN (EXCLUSIVO ADMIN) ---
    suspend fun rechazarPublicacion(
        publicacionId: String,
        notasInternas: String? = null
    ): Result<Unit> {
        return try {
            supabase.from("publicaciones").update({
                set("estado", "RECHAZADO")
                if (notasInternas != null) set("notas_internas", notasInternas)
            }) {
                filter {
                    eq("id", publicacionId)
                }
            }
            invalidarCachesPublicacion(publicacionId)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al rechazar publicación: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- MANEJO DE LIKES EN PUBLICACIONES ---
    private suspend fun checkIsLikedByUser(publicacionId: String, usuarioId: String): Boolean {
        return try {
            val likes = supabase.from("publicacion_likes")
                .select {
                    filter {
                        eq("publicacion_id", publicacionId)
                        eq("usuario_id", usuarioId)
                    }
                }
                .decodeList<PublicacionLike>()
            likes.isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }

    suspend fun toggleLikePublicacion(publicacionId: String, usuarioId: String): Result<Boolean> {
        return try {
            val isLiked = checkIsLikedByUser(publicacionId, usuarioId)
            val nuevoEstado = if (isLiked) {
                supabase.from("publicacion_likes").delete {
                    filter {
                        eq("publicacion_id", publicacionId)
                        eq("usuario_id", usuarioId)
                    }
                }
                val countRes = supabase.from("publicacion_likes").select {
                    filter { eq("publicacion_id", publicacionId) }
                }.decodeList<PublicacionLike>()

                supabase.from("publicaciones").update({
                    set("likes_count", countRes.size)
                }) {
                    filter { eq("id", publicacionId) }
                }
                false to countRes.size
            } else {
                val nuevoLike = PublicacionLikeInsert(
                    publicacionId = publicacionId,
                    usuarioId = usuarioId
                )
                supabase.from("publicacion_likes").insert(nuevoLike)

                val countRes = supabase.from("publicacion_likes").select {
                    filter { eq("publicacion_id", publicacionId) }
                }.decodeList<PublicacionLike>()

                supabase.from("publicaciones").update({
                    set("likes_count", countRes.size)
                }) {
                    filter { eq("id", publicacionId) }
                }
                true to countRes.size
            }
            try {
                sincronizarLikePublicacionEnCache(
                    publicacionId,
                    usuarioId,
                    nuevoEstado.first,
                    nuevoEstado.second
                )
            } catch (cacheError: Exception) {
                Log.e(TAG, "El like se guardó en Supabase, pero no se pudo actualizar la caché local", cacheError)
            }
            Result.success(nuevoEstado.first)
        } catch (e: Exception) {
            Log.e(TAG, "Error en toggleLikePublicacion: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- COMENTARIOS Y RESPUESTAS ---
    suspend fun getComentariosConAutor(
        publicacionId: String,
        usuarioActualId: String
    ): Result<List<ComentarioConAutor>> {
        return try {
            val comentarios = LocalCacheStore.getOrFetch(
                cacheKey = "publicacion:comentarios:$publicacionId:$usuarioActualId",
                decode = { Json.decodeFromString<List<ComentarioConAutor>>(it) },
                encode = { Json.encodeToString(it) }
            ) {
                val comentariosRaw = supabase.from("publicacion_comentarios")
                    .select {
                        filter { eq("publicacion_id", publicacionId) }
                    }
                    .decodeList<PublicacionComentario>()

                val todosConAutor = comentariosRaw.map { com ->
                    val autorRes = UsuarioRepository.getUser(com.autorId).getOrNull()
                    val isLiked = checkComentarioIsLikedByUser(com.id ?: "", usuarioActualId)
                    ComentarioConAutor(
                        comentario = com,
                        autorNombre = autorRes?.name?.ifBlank { "Usuario" } ?: "Usuario",
                        autorRol = mapRolToNombre(autorRes?.role ?: "JUG"),
                        isLikedByCurrentUser = isLiked,
                        tiempoRelativo = calcularTiempoRelativo(com.createdAt)
                    )
                }

                val comentariosPadre = todosConAutor.filter { it.comentario.comentarioPadreId == null }
                comentariosPadre.map { padre ->
                    val respuestas = todosConAutor
                        .filter { it.comentario.comentarioPadreId == padre.comentario.id }
                        .sortedBy { it.comentario.createdAt }
                    padre.copy(respuestas = respuestas)
                }.sortedBy { it.comentario.createdAt }
            }

            Result.success(comentarios)
        } catch (e: Exception) {
            Log.e(TAG, "Error al obtener comentarios: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun agregarComentario(
        publicacionId: String,
        autorId: String,
        contenido: String,
        comentarioPadreId: String? = null
    ): Result<Unit> {
        return try {
            val comentarioInsert = PublicacionComentarioInsert(
                publicacionId = publicacionId,
                autorId = autorId,
                comentarioPadreId = comentarioPadreId,
                contenido = contenido
            )
            val insertResult = supabase.from("publicacion_comentarios")
                .insert(comentarioInsert) {
                    select()
                }
            val comentario = insertResult.decodeSingle<PublicacionComentario>()

            val autor = UsuarioRepository.getUser(autorId).getOrNull()
            val nombreAutor = autor?.name?.ifBlank { "Usuario" } ?: "Usuario"
            val rolAutor = mapRolToNombre(autor?.role ?: "JUG")
            val tiempoComentario = calcularTiempoRelativo(comentario.createdAt)
            val comentarioConAutor = ComentarioConAutor(
                comentario = comentario,
                autorNombre = nombreAutor,
                autorRol = rolAutor,
                tiempoRelativo = tiempoComentario
            )

            val comentariosCount = try {
                val count = supabase.from("publicacion_comentarios").select {
                    filter { eq("publicacion_id", publicacionId) }
                }.decodeList<PublicacionComentario>().size
                supabase.from("publicaciones").update({
                    set("comments_count", count)
                }) {
                    filter { eq("id", publicacionId) }
                }
                count
            } catch (countError: Exception) {
                Log.e(TAG, "El comentario se guardó, pero no se pudo actualizar su contador remoto", countError)
                null
            }

            try {
                LocalCacheStore.updateByPrefix("publicacion:comentarios:$publicacionId:") { payload ->
                    val actuales = Json.decodeFromString<List<ComentarioConAutor>>(payload)
                    val actualizados = if (actuales.any { it.comentario.id == comentario.id }) {
                        actuales
                    } else {
                        agregarComentarioAlArbol(actuales, comentarioConAutor)
                    }
                    Json.encodeToString(actualizados)
                }
            } catch (cacheError: Exception) {
                Log.e(TAG, "El comentario se guardó en Supabase, pero no se pudo actualizar su caché local", cacheError)
            }
            try {
                sincronizarContadorComentariosEnCache(publicacionId, comentariosCount)
            } catch (cacheError: Exception) {
                Log.e(TAG, "No se pudo actualizar el contador de comentarios en la caché local", cacheError)
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error al agregar comentario: ${e.message}", e)
            Result.failure(e)
        }
    }

    private suspend fun checkComentarioIsLikedByUser(comentarioId: String, usuarioId: String): Boolean {
        return try {
            val likes = supabase.from("comentario_likes")
                .select {
                    filter {
                        eq("comentario_id", comentarioId)
                        eq("usuario_id", usuarioId)
                    }
                }
                .decodeList<ComentarioLike>()
            likes.isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun sincronizarLikePublicacionEnCache(
        publicacionId: String,
        usuarioId: String,
        isLiked: Boolean,
        likesCount: Int
    ) {
        LocalCacheStore.getByPrefix("publicaciones:feed:")
            .filter { it.cacheKey.contains(":$usuarioId:") }
            .forEach { entry ->
                LocalCacheStore.updateIfPresent(entry.cacheKey) { payload ->
                    val publicaciones = Json.decodeFromString<List<PublicacionConAutor>>(payload)
                    Json.encodeToString(publicaciones.map { publicacion ->
                        if (publicacion.publicacion.id == publicacionId) {
                            publicacion.copy(
                                publicacion = publicacion.publicacion.copy(likesCount = likesCount),
                                isLikedByCurrentUser = isLiked
                            )
                        } else {
                            publicacion
                        }
                    })
                }
            }
        LocalCacheStore.updateByPrefix("publicacion:detalle:$publicacionId:") { payload ->
            val publicacion = Json.decodeFromString<PublicacionConAutor>(payload)
            Json.encodeToString(
                publicacion.copy(
                    publicacion = publicacion.publicacion.copy(likesCount = likesCount),
                    isLikedByCurrentUser = isLiked
                )
            )
        }
    }

    private suspend fun sincronizarLikeComentarioEnCache(
        comentarioId: String,
        usuarioId: String,
        isLiked: Boolean,
        likesCount: Int
    ) {
        LocalCacheStore.getByPrefix("publicacion:comentarios:")
            .filter { it.cacheKey.endsWith(":$usuarioId") }
            .forEach { entry ->
                LocalCacheStore.updateIfPresent(entry.cacheKey) { payload ->
                    val comentarios = Json.decodeFromString<List<ComentarioConAutor>>(payload)
                    Json.encodeToString(
                        actualizarComentarioEnArbol(comentarios, comentarioId) { comentario ->
                            comentario.copy(
                                comentario = comentario.comentario.copy(likesCount = likesCount),
                                isLikedByCurrentUser = isLiked
                            )
                        }
                    )
                }
            }
    }

    private suspend fun sincronizarContadorComentariosEnCache(
        publicacionId: String,
        commentsCount: Int?
    ) {
        fun actualizar(publicacion: PublicacionConAutor): PublicacionConAutor {
            if (publicacion.publicacion.id != publicacionId) return publicacion
            val total = commentsCount ?: (publicacion.publicacion.commentsCount + 1)
            return publicacion.copy(
                publicacion = publicacion.publicacion.copy(commentsCount = total)
            )
        }

        listOf(
            "publicaciones:feed:",
            "publicaciones:pendientes:",
            "publicaciones:cambios:"
        ).forEach { prefix ->
            LocalCacheStore.updateByPrefix(prefix) { payload ->
                val publicaciones = Json.decodeFromString<List<PublicacionConAutor>>(payload)
                Json.encodeToString(publicaciones.map(::actualizar))
            }
        }
        LocalCacheStore.updateByPrefix("publicacion:detalle:$publicacionId:") { payload ->
            Json.encodeToString(actualizar(Json.decodeFromString(payload)))
        }
    }

    private suspend fun invalidarListasPendientes(academiaId: String) {
        try {
            LocalCacheStore.removeByPrefix("publicaciones:pendientes:$academiaId:")
            LocalCacheStore.removeByPrefix("comunidad:miembros:$academiaId:")
        } catch (cacheError: Exception) {
            Log.e(TAG, "No se pudieron invalidar listas locales de publicaciones", cacheError)
        }
    }

    private suspend fun invalidarCachesPublicacion(publicacionId: String, academiaId: String? = null) {
        try {
            val academiaCacheada = academiaId ?: LocalCacheStore
                .getByPrefix("publicacion:detalle:$publicacionId:")
                .firstOrNull()
                ?.payload
                ?.let { Json.decodeFromString<PublicacionConAutor>(it).publicacion.academiaId }
            val prefijos = if (!academiaCacheada.isNullOrBlank()) {
                listOf(
                    "publicaciones:feed:$academiaCacheada:",
                    "publicaciones:pendientes:$academiaCacheada:",
                    "publicaciones:cambios:$academiaCacheada:"
                )
            } else {
                listOf(
                    "publicaciones:feed:",
                    "publicaciones:pendientes:",
                    "publicaciones:cambios:"
                )
            }
            prefijos.forEach { LocalCacheStore.removeByPrefix(it) }
            LocalCacheStore.removeByPrefix("publicacion:detalle:$publicacionId:")
        } catch (cacheError: Exception) {
            Log.e(TAG, "No se pudieron invalidar las cachés de la publicación $publicacionId", cacheError)
        }
    }

    private fun agregarComentarioAlArbol(
        comentarios: List<ComentarioConAutor>,
        nuevo: ComentarioConAutor
    ): List<ComentarioConAutor> {
        val padreId = nuevo.comentario.comentarioPadreId
        if (padreId == null) {
            return (comentarios + nuevo).sortedBy { it.comentario.createdAt }
        }

        return comentarios.map { comentario ->
            if (comentario.comentario.id == padreId) {
                comentario.copy(
                    respuestas = (comentario.respuestas + nuevo)
                        .sortedBy { it.comentario.createdAt }
                )
            } else {
                comentario.copy(
                    respuestas = agregarComentarioAlArbol(comentario.respuestas, nuevo)
                )
            }
        }
    }

    private fun actualizarComentarioEnArbol(
        comentarios: List<ComentarioConAutor>,
        comentarioId: String,
        actualizar: (ComentarioConAutor) -> ComentarioConAutor
    ): List<ComentarioConAutor> = comentarios.map { comentario ->
        val actual = if (comentario.comentario.id == comentarioId) actualizar(comentario) else comentario
        actual.copy(
            respuestas = actualizarComentarioEnArbol(actual.respuestas, comentarioId, actualizar)
        )
    }

    suspend fun toggleLikeComentario(comentarioId: String, usuarioId: String): Result<Boolean> {
        return try {
            val isLiked = checkComentarioIsLikedByUser(comentarioId, usuarioId)
            val nuevoEstado = if (isLiked) {
                supabase.from("comentario_likes").delete {
                    filter {
                        eq("comentario_id", comentarioId)
                        eq("usuario_id", usuarioId)
                    }
                }
                val countRes = supabase.from("comentario_likes").select {
                    filter { eq("comentario_id", comentarioId) }
                }.decodeList<ComentarioLike>()

                supabase.from("publicacion_comentarios").update({
                    set("likes_count", countRes.size)
                }) {
                    filter { eq("id", comentarioId) }
                }
                false to countRes.size
            } else {
                val nuevoLike = ComentarioLikeInsert(
                    comentarioId = comentarioId,
                    usuarioId = usuarioId
                )
                supabase.from("comentario_likes").insert(nuevoLike)

                val countRes = supabase.from("comentario_likes").select {
                    filter { eq("comentario_id", comentarioId) }
                }.decodeList<ComentarioLike>()

                supabase.from("publicacion_comentarios").update({
                    set("likes_count", countRes.size)
                }) {
                    filter { eq("id", comentarioId) }
                }
                true to countRes.size
            }
            try {
                sincronizarLikeComentarioEnCache(
                    comentarioId,
                    usuarioId,
                    nuevoEstado.first,
                    nuevoEstado.second
                )
            } catch (cacheError: Exception) {
                Log.e(TAG, "El like del comentario se guardó, pero no se pudo actualizar la caché local", cacheError)
            }
            Result.success(nuevoEstado.first)
        } catch (e: Exception) {
            Log.e(TAG, "Error en toggleLikeComentario: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- OBTENER LOS ÚLTIMOS 5 AUTORES DE PUBLICACIONES CON SU AVATAR Y NOMBRE CORTO (MÁX 10 CARACTERES) ---
    suspend fun getMiembrosComunidad(academiaId: String, usuarioActualId: String): Result<List<MiembroComunidad>> {
        return try {
            val miembros = LocalCacheStore.getOrFetch(
                cacheKey = "comunidad:miembros:$academiaId:$usuarioActualId",
                decode = { Json.decodeFromString<List<MiembroComunidad>>(it) },
                encode = { Json.encodeToString(it) }
            ) {
                // 1. Consultar publicaciones de la academia ordenadas por fecha reciente
                val publicaciones = supabase.from("publicaciones")
                    .select {
                        filter { eq("academia_id", academiaId) }
                    }
                    .decodeList<Publicacion>()
                    .sortedByDescending { it.createdAt }

                // 2. Extraer hasta 5 IDs únicos de los últimos autores
                val autorIdsUnicos = publicaciones
                    .map { it.autorId }
                    .distinct()
                    .take(5)

                val autorIdsFinales = if (autorIdsUnicos.isEmpty() && usuarioActualId.isNotBlank()) {
                    listOf(usuarioActualId)
                } else {
                    autorIdsUnicos
                }

                // 3. Mapear cada autor con avatar y primeros 10 caracteres del nombre
                autorIdsFinales.map { autorId ->
                    val usr = UsuarioRepository.getUser(autorId).getOrNull()
                    val jugadorPerfil = UsuarioRepository.getPlayerProfile(autorId).getOrNull()

                    val esUsuarioActual = (autorId == usuarioActualId)
                    val nombreCompleto = usr?.name?.trim() ?: "Usuario"

                    // Formato: "Tú" para el usuario actual, o máximo 10 caracteres del nombre
                    val nombreFormateado = if (esUsuarioActual) {
                        "Tú"
                    } else {
                        if (nombreCompleto.length > 10) nombreCompleto.take(10) else nombreCompleto
                    }

                    MiembroComunidad(
                        id = autorId,
                        nombre = nombreFormateado,
                        rol = mapRolToNombre(usr?.role ?: "JUG"),
                        avatarUrl = jugadorPerfil?.fotografiaUrl,
                        esUsuarioActual = esUsuarioActual
                    )
                }.sortedByDescending { it.esUsuarioActual }
            }

            Result.success(miembros)
        } catch (e: Exception) {
            Log.e(TAG, "Error al obtener últimos autores de publicaciones: ${e.message}", e)
            Result.failure(e)
        }
    }

    // --- FUNCIONES AUXILIARES DE FECHA Y ROL ---
    fun mapRolToNombre(roleCode: String): String {
        return when (roleCode.uppercase()) {
            "DT" -> "Entrenador"
            "ADM" -> "Admin"
            "PAD" -> "Padre"
            "JUG" -> "Jugador"
            else -> "Miembro"
        }
    }

    private fun primerNombre(fullName: String): String {
        val partes = fullName.trim().split(" ")
        return if (partes.isNotEmpty() && partes[0].isNotBlank()) partes[0] else "Usuario"
    }

    private fun calcularTiempoRelativo(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return "Recientemente"
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            val date = sdf.parse(isoTimestamp) ?: return "Recientemente"
            val diffMs = System.currentTimeMillis() - date.time

            val minutos = diffMs / (1000 * 60)
            val horas = minutos / 60
            val dias = horas / 24

            when {
                minutos < 1 -> "Ahora mismo"
                minutos < 60 -> "Hace ${minutos}m"
                horas < 24 -> "Hace ${horas}h"
                else -> "Hace ${dias}d"
            }
        } catch (e: Exception) {
            "Hace un momento"
        }
    }

    fun formatearFechaHoraCompleta(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return "Recientemente"
        return try {
            val sdfInput = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
            sdfInput.timeZone = TimeZone.getTimeZone("UTC")
            val date = sdfInput.parse(isoTimestamp) ?: return "Recientemente"

            val sdfOutput = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
            sdfOutput.format(date)
        } catch (e: Exception) {
            "Recientemente"
        }
    }
}
