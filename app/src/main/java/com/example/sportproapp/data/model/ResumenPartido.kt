package com.example.sportproapp.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// DTO para la tabla 'resumen_partido' en Supabase.
// Los campos no tienen valores por defecto para que siempre se envíen al guardar.
@Serializable
data class ResumenPartido(
    @SerialName("partido_id") val partidoId: Long,
    @SerialName("texto_generado") val textoGenerado: String,
    @SerialName("texto_aprobado") val textoAprobado: String?,
    @SerialName("estado") val estado: String,
    @SerialName("generado_con_ia") val generadoConIa: Boolean,
    @SerialName("regeneraciones") val regeneraciones: Int,
    @SerialName("generado_por") val generadoPor: String?,
    @SerialName("aprobado_por") val aprobadoPor: String?,
    @SerialName("aprobado_en") val aprobadoEn: String?,
    @SerialName("actualizado_en") val actualizadoEn: String
) {
    val estaAprobado: Boolean get() = estado == ESTADO_APROBADO

    companion object {
        const val ESTADO_BORRADOR = "BORRADOR"
        const val ESTADO_APROBADO = "APROBADO"
    }
}
