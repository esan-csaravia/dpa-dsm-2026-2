package com.example.sportprog3.data.remote

import com.google.firebase.Timestamp
import com.example.sportprog3.data.model.isGoalFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class MatchFirestoreMapperTest {
    private fun eventData() = mapOf(
        "tipo" to "Gol",
        "minuto" to 12L,
        "periodo" to 1L,
        "equipoId" to "local",
        "creadoPor" to "entrenador",
        "creadoEn" to Timestamp(100L, 500_000_000),
        "anulado" to false
    )

    @Test
    fun mapsFirestoreTimestampsToDomainMilliseconds() {
        val event = MatchFirestoreMapper.event("event-1", eventData() + mapOf(
            "editadoPor" to "entrenador",
            "editadoEn" to Timestamp(120L, 0),
            "asistenciaId" to "asistente",
            "asistenciaNombre" to "Jugador 2"
        ))

        assertEquals("event-1", event.eventoId)
        assertEquals(100_500L, event.creadoEn)
        assertEquals(120_000L, event.editadoEn)
        assertEquals(12, event.minuto)
        assertEquals("", event.jugadorId)
        assertEquals("asistente", event.asistenciaId)
        assertEquals("Jugador 2", event.asistenciaNombre)
        assertFalse(event.anulado)
    }

    @Test
    fun mapsLiveClockAndState() {
        val data = mapOf(
            "equipoLocalId" to "local",
            "equipoLocalNombre" to "Local",
            "equipoVisitanteId" to "visitante",
            "equipoVisitanteNombre" to "Visitante",
            "estado" to "EN_VIVO",
            "periodo" to 2L,
            "fase" to "SEGUNDO_TIEMPO",
            "relojBaseMs" to 2_700_000L,
            "relojInicioEn" to Timestamp(100L, 0)
        )
        val live = MatchFirestoreMapper.live(data)

        assertEquals("SEGUNDO_TIEMPO", live.fase)
        assertEquals(2, live.periodo)
        assertEquals(2_700_000L, live.relojBaseMs)
        assertEquals(100_000L, live.relojInicioEn)
        assertEquals(0L, MatchFirestoreMapper.live(data + ("relojInicioEn" to null)).relojInicioEn)
        assertThrows(IllegalArgumentException::class.java) {
            MatchFirestoreMapper.live(data - "relojInicioEn")
        }
    }

    @Test
    fun optionalEditTimestampIsZeroUntilEdited() {
        assertEquals(0L, MatchFirestoreMapper.event("event", eventData()).editadoEn)
        assertEquals("inicial", MatchFirestoreMapper.event("event", eventData()).ejecucionId)
        assertEquals("next-execution", MatchFirestoreMapper.event(
            "event", eventData() + ("ejecucionId" to "next-execution")
        ).ejecucionId)
    }

    @Test
    fun ordersEventsByPeriodThenMinuteThenTimestampThenDocumentId() {
        val base = MatchFirestoreMapper.event("b", eventData())
        val ordered = listOf(
            base,
            base.copy(eventoId = "c", creadoEn = base.creadoEn + 1),
            base.copy(eventoId = "a"),
            base.copy(eventoId = "first", minuto = 1),
            base.copy(eventoId = "second-half", periodo = 2, minuto = 0)
        ).sortedWith(MatchFirestoreMapper.eventOrder)

        assertEquals(listOf("first", "a", "b", "c", "second-half"), ordered.map { it.eventoId })
    }

    @Test
    fun scoreCountsLegacyGoalsOnlyForCurrentExecutionAndTeam() {
        val goal = MatchFirestoreMapper.event("goal", eventData())
        assertEquals(true, goal.copy(tipo = "GOL").isGoalFor("inicial", "local"))
        assertEquals(false, goal.copy(anulado = true).isGoalFor("inicial", "local"))
        assertEquals(false, goal.copy(ejecucionId = "old").isGoalFor("inicial", "local"))
        assertEquals(false, goal.isGoalFor("inicial", "visitante"))
        assertEquals(false, goal.copy(tipo = "Falta").isGoalFor("inicial", "local"))
    }

    @Test
    fun rejectsRealtimeDatabaseNumericTimestamps() {
        assertThrows(IllegalArgumentException::class.java) {
            MatchFirestoreMapper.event("event", eventData() + ("creadoEn" to 100_500L))
        }
    }

    @Test
    fun rejectsMalformedDocumentsInsteadOfShowingEmptyEvents() {
        assertThrows(IllegalArgumentException::class.java) {
            MatchFirestoreMapper.event("event", eventData() - "tipo")
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatchFirestoreMapper.event("event", eventData() - "creadoEn")
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatchFirestoreMapper.event("event", eventData() + ("minuto" to Long.MAX_VALUE))
        }
    }
}
