package com.example.sportprog3.data.remote

import kotlinx.coroutines.flow.MutableStateFlow

data class MatchContext(val academiaId: String, val equipoId: String, val partidoId: String)

object MatchSelection {
    val DEFAULT = MatchContext("academia-demo", "los-cedros", "partido-demo-001")
    val current = MutableStateFlow(DEFAULT)

    /** Forgets the selected match, e.g. when the session ends. */
    fun reset() {
        current.value = DEFAULT
    }

    fun select(context: MatchContext) {
        require(listOf(context.academiaId, context.equipoId, context.partidoId).all {
            it.isNotBlank() && '/' !in it
        }) { "Contexto de partido inválido." }
        current.value = context
    }
}
