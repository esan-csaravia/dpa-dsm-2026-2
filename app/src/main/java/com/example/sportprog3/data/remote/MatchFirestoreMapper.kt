package com.example.sportprog3.data.remote

import com.example.sportprog3.data.model.MatchEventModel
import com.example.sportprog3.data.model.MatchLiveModel
import com.google.firebase.Timestamp

internal object MatchFirestoreMapper {
    val eventOrder: Comparator<MatchEventModel> =
        compareBy({ it.periodo }, { it.minuto }, { it.creadoEn }, { it.eventoId })

    fun live(data: Map<String, Any?>) = MatchLiveModel(
        equipoLocalId = data.text("equipoLocalId"),
        equipoLocalNombre = data.text("equipoLocalNombre"),
        equipoVisitanteId = data.text("equipoVisitanteId"),
        equipoVisitanteNombre = data.text("equipoVisitanteNombre"),
        estado = data.text("estado"),
        periodo = data.integer("periodo", 1),
        fase = data.text("fase"),
        relojBaseMs = data.long("relojBaseMs"),
        relojInicioEn = if (data.containsKey("relojInicioEn") && data["relojInicioEn"] == null) {
            0L
        } else data.timestampMillis("relojInicioEn"),
        ejecucionId = data.executionId()
    )

    fun event(id: String, data: Map<String, Any?>) = MatchEventModel(
        eventoId = id,
        tipo = data.text("tipo"),
        minuto = data.integer("minuto", 0),
        periodo = data.integer("periodo", 1),
        equipoId = data.text("equipoId"),
        jugadorId = data.optionalText("jugadorId"),
        jugadorNombre = data.optionalText("jugadorNombre"),
        asistenciaId = data.optionalText("asistenciaId"),
        asistenciaNombre = data.optionalText("asistenciaNombre"),
        observaciones = data.optionalText("observaciones"),
        creadoPor = data.text("creadoPor"),
        creadoEn = data.timestampMillis("creadoEn"),
        editadoPor = data.optionalText("editadoPor"),
        editadoEn = data.timestampMillis("editadoEn", optional = true),
        anulado = data["anulado"] as? Boolean
            ?: throw IllegalArgumentException("anulado debe ser Boolean"),
        ejecucionId = data.executionId()
    )

    private fun Map<String, Any?>.executionId(): String =
        if (containsKey("ejecucionId")) text("ejecucionId") else "inicial"

    private fun Map<String, Any?>.text(field: String): String =
        this[field] as? String ?: throw IllegalArgumentException("$field debe ser String")

    private fun Map<String, Any?>.optionalText(field: String): String =
        if (containsKey(field)) text(field) else ""

    private fun Map<String, Any?>.long(field: String, default: Long = 0L): Long =
        if (!containsKey(field)) default
        else this[field] as? Long ?: throw IllegalArgumentException("$field debe ser Long")

    private fun Map<String, Any?>.integer(field: String, default: Int): Int {
        val value = long(field, default.toLong())
        require(value in Int.MIN_VALUE..Int.MAX_VALUE) { "$field fuera de rango" }
        return value.toInt()
    }

    private fun Map<String, Any?>.timestampMillis(field: String, optional: Boolean = false): Long {
        if (optional && !containsKey(field)) return 0L
        val value = this[field]
        require(value is Timestamp) { "$field debe ser Timestamp de Firestore" }
        return value.toDate().time
    }
}
