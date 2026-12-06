package com.example.sportproapp.data.remote.supabase

import android.util.Log
import com.example.sportproapp.data.model.ResumenPartido
import com.example.sportproapp.data.remote.supabase
import io.github.jan.supabase.postgrest.from
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object ResumenPartidoRepository {

    private const val TAG = "ResumenPartidoRepo"

    // Máximo de veces que se puede volver a generar el resumen de un partido.
    const val MAX_REGENERACIONES = 3

    suspend fun getResumen(partidoId: Long): Result<ResumenPartido?> {
        return try {
            val resumen = supabase.from("resumen_partido")
                .select { filter { eq("partido_id", partidoId) } }
                .decodeList<ResumenPartido>()
                .firstOrNull()
            Result.success(resumen)
        } catch (e: Exception) {
            Log.e(TAG, "Error al obtener el resumen del partido $partidoId", e)
            Result.failure(e)
        }
    }

    /**
     * Guarda un texto recién generado como borrador. Al regenerar se descarta
     * la aprobación anterior y se suma una regeneración.
     */
    suspend fun guardarGenerado(
        partidoId: Long,
        texto: String,
        generadoConIa: Boolean,
        usuarioId: String?,
        anterior: ResumenPartido?
    ): Result<ResumenPartido> {
        val resumen = ResumenPartido(
            partidoId = partidoId,
            textoGenerado = texto,
            textoAprobado = null,
            estado = ResumenPartido.ESTADO_BORRADOR,
            generadoConIa = generadoConIa,
            regeneraciones = anterior?.let { it.regeneraciones + 1 } ?: 0,
            generadoPor = usuarioId,
            aprobadoPor = null,
            aprobadoEn = null,
            actualizadoEn = ahora()
        )
        return guardar(resumen)
    }

    /**
     * Guarda el texto revisado por el entrenador sin tocar el texto generado.
     */
    suspend fun aprobar(
        resumen: ResumenPartido,
        textoAprobado: String,
        usuarioId: String?
    ): Result<ResumenPartido> {
        val ahora = ahora()
        return guardar(
            resumen.copy(
                textoAprobado = textoAprobado,
                estado = ResumenPartido.ESTADO_APROBADO,
                aprobadoPor = usuarioId,
                aprobadoEn = ahora,
                actualizadoEn = ahora
            )
        )
    }

    private suspend fun guardar(resumen: ResumenPartido): Result<ResumenPartido> {
        return try {
            supabase.from("resumen_partido").upsert(resumen) {
                onConflict = "partido_id"
            }
            Result.success(resumen)
        } catch (e: Exception) {
            Log.e(TAG, "Error al guardar el resumen del partido ${resumen.partidoId}", e)
            Result.failure(e)
        }
    }

    private fun ahora(): String {
        val formato = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        formato.timeZone = TimeZone.getTimeZone("UTC")
        return formato.format(Date())
    }
}
