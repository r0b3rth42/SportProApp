package com.example.sportproapp.data.moderation

import android.util.Log
import com.example.sportproapp.data.remote.SUPABASE_PUBLISHABLE_KEY
import com.example.sportproapp.data.remote.SUPABASE_URL
import com.google.firebase.auth.FirebaseAuth
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.Normalizer
import java.util.Locale
import java.util.regex.Pattern
import kotlin.coroutines.resume

data class ModeracionResult(
    val esAprobado: Boolean,
    val mensajeError: String? = null
)

/**
 * Agente Inteligente de Moderación de Contenido con IA (Google Gemini API / LLM Agent)
 * para la detección de lenguaje ofensivo, groserías, violencia y acoso en comentarios.
 */
object ComentarioModerator {

    private const val TAG = "ComentarioModerator"

    private val httpClient = HttpClient(Android) {
        engine {
            connectTimeout = 15_000
            socketTimeout = 70_000
        }
    }

    private val jsonParser = Json { ignoreUnknownKeys = true }

    /**
     * Evalúa el comentario utilizando un Agente de IA Generativa (LLM).
     * Si el servicio remoto falla, utiliza el filtro estricto de respaldo.
     */
    suspend fun evaluarComentario(texto: String): ModeracionResult {
        if (texto.isBlank()) return ModeracionResult(true)

        val resultadoIA = evaluarConAgenteIA(texto)
        if (resultadoIA != null) {
            return resultadoIA
        }

        // Respaldo local: análisis de reglas y patrones de groserías.
        return evaluarRespaldoLocal(texto)
    }

    /**
     * La Edge Function mantiene la clave de Gemini en el servidor y valida el token de Firebase.
     */
    private suspend fun evaluarConAgenteIA(texto: String): ModeracionResult? {
        val idToken = obtenerTokenFirebase() ?: return null
        return try {
            val response = httpClient.post("$SUPABASE_URL/functions/v1/moderar-comentario") {
                header("apikey", SUPABASE_PUBLISHABLE_KEY)
                header(HttpHeaders.Authorization, "Bearer $SUPABASE_PUBLISHABLE_KEY")
                header("x-firebase-id-token", idToken)
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject { put("texto", texto) }.toString())
            }
            if (response.status.value !in 200..299) {
                Log.w(TAG, "La moderación remota devolvió HTTP ${response.status.value}")
                return null
            }

            val result = jsonParser.parseToJsonElement(response.bodyAsText()).jsonObject
            val aprobado = result["aprobado"]?.jsonPrimitive?.boolean
            if (aprobado == null) {
                Log.w(TAG, "La moderación remota devolvió una respuesta no válida")
                null
            } else if (aprobado) {
                ModeracionResult(esAprobado = true)
            } else {
                ModeracionResult(
                    esAprobado = false,
                    mensajeError = result["mensajeError"]?.jsonPrimitive?.content
                        ?: "Comentario tiene palabras o frases ofensivas y no será publicado"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error consultando la moderación remota (${e.javaClass.simpleName})")
            null
        }
    }

    private suspend fun obtenerTokenFirebase(): String? {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Log.w(TAG, "No hay una sesión de Firebase para la moderación remota")
            return null
        }

        return suspendCancellableCoroutine { continuation ->
            user.getIdToken(false).addOnCompleteListener { task ->
                if (!continuation.isActive) return@addOnCompleteListener
                if (task.isSuccessful) {
                    continuation.resume(task.result?.token)
                } else {
                    Log.e(TAG, "No se pudo obtener el token de Firebase", task.exception)
                    continuation.resume(null)
                }
            }
        }
    }

    // --- RESPALDO LOCAL DE SEGURIDAD (Detección por patrones e insultos) ---
    private val palabrasOfensivas = setOf(
        "mierda", "puta", "puto", "carajo", "pendejo", "pendeja", "maricon", "maricón",
        "concha", "culero", "culera", "chingar", "chingada", "chingado", "verga", "maldito",
        "maldita", "bastardo", "bastarda", "cabron", "cabrón", "coño", "hostia", "joder",
        "imbecil", "imbécil", "estúpido", "estúpida", "tarado", "tarada",
        "idiota", "zonzo", "zonza", "baboso", "babosa", "tonto", "tonta", "perra", "perro",
        "zorra", "malparido", "malparida", "hijo de puta", "conchesumadre", "ctm",
        "lpm", "hdp", "reputa", "asshole", "bitch", "bastard", "fuck", "shit", "dick",
        "crap", "cunt", "motherfucker", "whore", "slut", "idiot", "stupid", "dumb",
        "inutil", "inútil", "incompetente", "maldicion", "maldición", "manco", "asno",
        "basura", "asco", "muérete", "muerete", "lárgate", "largate", "violado", "violada, sonso"
    )

    private val patronesOfensivos = listOf(
        Pattern.compile("\\bhijo\\s+de\\s+puta\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bconcha\\s+de\\s+tu\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bvas\\s+a\\s+morir\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bte\\s+voy\\s+a\\s+(matar|golpear|romper)\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bno\\s+sirves\\s+para\\s+nada\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\beres\\s+un\\s+(inutil|idiota|estupido|basura)\\b", Pattern.CASE_INSENSITIVE),
        Pattern.compile("\\bve\\s+a\\s+la\\s+mierda\\b", Pattern.CASE_INSENSITIVE)
    )

    private fun evaluarRespaldoLocal(texto: String): ModeracionResult {
        val textoNormalizado = normalizarTexto(texto)

        for (patron in patronesOfensivos) {
            if (patron.matcher(textoNormalizado).find()) {
                return ModeracionResult(
                    esAprobado = false,
                    mensajeError = "Comentario tiene palabras o frases ofensivas y no será publicado"
                )
            }
        }

        val palabras = textoNormalizado.split(Regex("[\\s\\p{Punct}]+"))
        for (palabra in palabras) {
            val palabraLimpia = sustituirLeetspeak(palabra)
            if (palabrasOfensivas.contains(palabraLimpia) || palabrasOfensivas.contains(palabra)) {
                return ModeracionResult(
                    esAprobado = false,
                    mensajeError = "Comentario tiene palabras o frases ofensivas y no será publicado"
                )
            }
        }

        for (palabra in palabras) {
            val palabraLimpia = sustituirLeetspeak(palabra)
            for (ofensiva in palabrasOfensivas) {
                if (ofensiva.length >= 4 && palabraLimpia.contains(ofensiva)) {
                    return ModeracionResult(
                        esAprobado = false,
                        mensajeError = "Comentario tiene palabras o frases ofensivas y no será publicado"
                    )
                }
            }
        }

        return ModeracionResult(esAprobado = true)
    }

    private fun normalizarTexto(texto: String): String {
        var temp = texto.lowercase(Locale.getDefault())
        temp = Normalizer.normalize(temp, Normalizer.Form.NFD)
        temp = temp.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        temp = temp.replace(Regex("(.)\\1{2,}"), "$1$1")
        return temp
    }

    private fun sustituirLeetspeak(palabra: String): String {
        return palabra
            .replace('@', 'a')
            .replace('4', 'a')
            .replace('3', 'e')
            .replace('1', 'i')
            .replace('!', 'i')
            .replace('0', 'o')
            .replace('$', 's')
            .replace('5', 's')
            .replace('7', 't')
    }
}
