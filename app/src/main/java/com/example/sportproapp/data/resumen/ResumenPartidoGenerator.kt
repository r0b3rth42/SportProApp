package com.example.sportproapp.data.resumen

import android.util.Log
import com.example.sportproapp.data.model.EventoPartidoUI
import com.example.sportproapp.data.model.PartidoConDetalles
import com.example.sportproapp.data.remote.SUPABASE_PUBLISHABLE_KEY
import com.example.sportproapp.data.remote.SUPABASE_URL
import com.google.firebase.auth.FirebaseAuth
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.coroutines.resume

data class HechoResumen(
    val minuto: Int,
    val texto: String
)

data class ResumenGenerado(
    val hechos: List<HechoResumen>,
    val interpretacion: String
)

/**
 * Genera la crónica del partido con IA a partir de los eventos registrados.
 * La Edge Function mantiene la clave de Gemini en el servidor y valida el token de Firebase.
 */
object ResumenPartidoGenerator {

    private const val TAG = "ResumenPartidoGenerator"

    private val httpClient = HttpClient(Android) {
        engine {
            connectTimeout = 15_000
            socketTimeout = 70_000
        }
    }

    private val jsonParser = Json { ignoreUnknownKeys = true }

    /**
     * Devuelve null si el servicio remoto no está disponible, para que la pantalla
     * use el resumen local de respaldo.
     */
    suspend fun generar(
        partido: PartidoConDetalles,
        eventos: List<EventoPartidoUI>
    ): ResumenGenerado? {
        val idToken = obtenerTokenFirebase() ?: return null
        val eventosValidos = eventos.filter { it.id.isNotBlank() }
        val minutoPorEvento = eventosValidos.associate { it.id to it.minuto }

        // Solo viajan los datos del partido necesarios para la crónica.
        val cuerpo = buildJsonObject {
            putJsonObject("partido") {
                put("equipoLocal", partido.equipoLocalNombre)
                put("equipoVisitante", partido.equipoVisitanteNombre)
                put("golesLocal", partido.golesLocal ?: 0)
                put("golesVisitante", partido.golesVisitante ?: 0)
            }
            putJsonArray("eventos") {
                eventosValidos.forEach { evento ->
                    add(buildJsonObject {
                        put("id", evento.id)
                        put("minuto", evento.minuto)
                        put("tipo", evento.tipoEvento.name)
                        put("equipo", evento.equipoNombre)
                        put("jugador", evento.jugadorNombre)
                        put("jugadorSale", evento.jugadorSaleNombre)
                        put("detalle", evento.detalle)
                    })
                }
            }
        }

        return try {
            val response = httpClient.post("$SUPABASE_URL/functions/v1/resumen-partido") {
                header("apikey", SUPABASE_PUBLISHABLE_KEY)
                header(HttpHeaders.Authorization, "Bearer $SUPABASE_PUBLISHABLE_KEY")
                header("x-firebase-id-token", idToken)
                contentType(ContentType.Application.Json)
                setBody(cuerpo.toString())
            }
            if (response.status.value !in 200..299) {
                Log.w(TAG, "El resumen remoto devolvió HTTP ${response.status.value}")
                return null
            }

            val result = jsonParser.parseToJsonElement(response.bodyAsText()).jsonObject
            val interpretacion = result["interpretacion"]?.jsonPrimitive?.content?.trim().orEmpty()
            val hechos = result["hechos"]?.jsonArray.orEmpty().mapNotNull { elemento ->
                val hecho = elemento.jsonObject
                val minuto = minutoPorEvento[hecho["eventoId"]?.jsonPrimitive?.content]
                val texto = hecho["texto"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (minuto == null || texto.isEmpty()) null else HechoResumen(minuto, texto)
            }.sortedBy { it.minuto }

            if (interpretacion.isEmpty()) {
                Log.w(TAG, "El resumen remoto devolvió una respuesta no válida")
                null
            } else {
                ResumenGenerado(hechos = hechos, interpretacion = interpretacion)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error consultando el resumen remoto (${e.javaClass.simpleName})")
            null
        }
    }

    private suspend fun obtenerTokenFirebase(): String? {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Log.w(TAG, "No hay una sesión de Firebase para generar el resumen")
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
}
