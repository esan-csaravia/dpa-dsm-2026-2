package com.example.sportprog3.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchSummaryRulesTest {
    private val source = SummarySource(
        context = MatchContext("a", "e", "p"),
        ejecucionId = "inicial",
        revisionEventos = 5,
        local = "Los Cedros",
        visitante = "Deportivo Surco",
        golesLocal = 1,
        golesVisitante = 0,
        eventos = listOf(
            SummaryEvent("i", "Inicio", 0, 1, ""),
            SummaryEvent("g", "Gol", 13, 1, "Los Cedros", "#9 Thiago Ramos"),
            SummaryEvent("c", "Cambio", 60, 2, "Los Cedros", sale = "#8 Andrés", entra = "#10 Nico"),
            SummaryEvent("f", "Falta", 75, 2, "Deportivo Surco"),
            SummaryEvent("x", "Fin del partido", 90, 2, "")
        )
    )

    @Test
    fun promptContainsEveryEventAndFinalScore() {
        val prompt = MatchSummaryRules.userPrompt(source)
        assertTrue(prompt.contains("Los Cedros 1 - 0 Deportivo Surco"))
        assertTrue(prompt.contains("13′ (1.er tiempo) Gol · equipo: Los Cedros · jugador: #9 Thiago Ramos"))
        assertTrue(prompt.contains("sale: #8 Andrés · entra: #10 Nico"))
        assertTrue(prompt.contains("75′ (2.º tiempo) Falta · equipo: Deportivo Surco · jugador: no identificado"))
        assertTrue(prompt.contains("90′ (2.º tiempo) Fin del partido"))
        assertEquals(5, prompt.lines().count { Regex("""^\d+\. """).containsMatchIn(it) })
    }

    @Test
    fun includesInitialPromptBeforeEventsWithoutReplacingSource() {
        val prompt = MatchSummaryRules.userPrompt(source, "  Usa un tono deportivo.  ")
        assertTrue(prompt.indexOf("Usa un tono deportivo.") < prompt.indexOf("Partido:"))
        assertTrue(prompt.contains("Los Cedros 1 - 0 Deportivo Surco"))
        assertTrue(prompt.contains("no son hechos del partido"))
        assertEquals(MatchSummaryRules.userPrompt(source), MatchSummaryRules.userPrompt(source, "  "))
        assertTrue(runCatching {
            MatchSummaryRules.userPrompt(source, "a".repeat(MatchSummaryRules.MAX_INITIAL_PROMPT + 1))
        }.isFailure)
    }

    @Test
    fun acceptsTextTraceableToEvents() {
        val text = "Los Cedros venció 1-0. #9 Thiago Ramos anotó al 13′ y al minuto 60 entró #10 Nico."
        assertEquals(emptyList<String>(), MatchSummaryRules.validate(text, source))
    }

    @Test
    fun flagsInventedMinutesScoresAndDorsals() {
        val issues = MatchSummaryRules.validate("Ganó 2-1 con gol de #7 al 33′.", source)
        assertTrue(issues.any { it.contains("33") })
        assertTrue(issues.any { it.contains("2-1") })
        assertTrue(issues.any { it.contains("#7") })
    }

    @Test
    fun rejectsBlankText() {
        assertEquals(1, MatchSummaryRules.validate("  ", source).size)
    }
}
