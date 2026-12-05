package com.example.sportproapp.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EntrenadorPerfil(
    @SerialName("id") val id: String,
    @SerialName("equipo_id") val equipoId: String? = null,
    @SerialName("licencia_numero") val licenciaNumero: String? = null
)

@Serializable
data class SolicitudEntrenador(
    @SerialName("id") val id: String? = null,
    @SerialName("entrenador_id") val entrenadorId: String,
    @SerialName("equipo_id") val equipoId: String,
    @SerialName("licencia_numero") val licenciaNumero: String,
    @SerialName("estado") val estado: String = "PENDIENTE",
    @SerialName("decidido_por") val decididoPor: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

data class SolicitudEntrenadorDetalle(
    val solicitud: SolicitudEntrenador,
    val entrenadorNombre: String,
    val equipoNombre: String
)
