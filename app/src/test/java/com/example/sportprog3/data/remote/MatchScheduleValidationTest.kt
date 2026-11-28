package com.example.sportprog3.data.remote

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchScheduleValidationTest {
    private val zone = ZoneId.of("America/Lima")
    private val future = MatchScheduleValidation.parseDateTime("2030-01-02", "16:30", zone)
    private fun draft() = MatchScheduleDraft("externo-123", "Rival", "LOCAL", future, "cancha-1", "Estadio")

    @Test fun selectedRosterTeamMustStillBeAuthorizedInTheSameAcademy() {
        val teams = listOf(SchedulingTeam("a", "Equipo A"), SchedulingTeam("b", "Equipo B"))
        val preferred = AcademyTeam("academia-1", "b", "Equipo B", "")
        assertEquals("b", SchedulingTeamSelection.initial("academia-1", teams, preferred))
        assertEquals(null, SchedulingTeamSelection.initial("academia-2", teams, preferred))
        assertEquals(null, SchedulingTeamSelection.initial("academia-1", teams.take(1), preferred))
        assertEquals("a", SchedulingTeamSelection.initial("academia-1", teams, null))
        assertEquals(null, SchedulingTeamSelection.initial("academia-1", emptyList(), null))
    }

    @Test fun onlyUnstartedMatchesAreSelectableForLiveOperation() {
        val match = ScheduledMatch("m1", "r1", "Rival", "LOCAL", future,
            "cancha-1", "Estadio", "PROGRAMADO", "SIN_INICIAR")
        assertTrue(match.isPendingStart())
        assertTrue(match.copy(estado = "EN_VIVO").isPendingStart())
        assertTrue(!match.copy(estado = "FINALIZADO").isPendingStart())
        assertTrue(!match.copy(fase = "PRIMER_TIEMPO").isPendingStart())
    }

    @Test fun acceptsFutureAlignedSchedule() {
        MatchScheduleValidation.validate(draft(), future - 1)
    }

    @Test fun startedMatchesRemainAvailableToContinue() {
        val match = ScheduledMatch("m1", "r1", "Rival", "LOCAL", future,
            "cancha-1", "Estadio", "PROGRAMADO", "SIN_INICIAR")
        assertTrue(!match.isInProgress())
        listOf("PRIMER_TIEMPO", "ENTRETIEMPO", "SEGUNDO_TIEMPO").forEach { phase ->
            assertTrue(match.copy(estado = phase, fase = phase).isInProgress())
            assertTrue(match.copy(estado = "EN_VIVO", fase = phase).isInProgress())
        }
        listOf("FINALIZADO", "CANCELADO").forEach { status ->
            assertTrue(!match.copy(estado = status, fase = "PRIMER_TIEMPO").isInProgress())
        }
        assertTrue(!match.copy(estado = "EN_VIVO", fase = "FINALIZADO").isInProgress())
    }

    @Test fun rejectsInvalidDatesTimesAndFormats() {
        listOf("2030-02-29" to "16:30", "2030-01-02" to "24:00",
            "2030-1-02" to "16:30", "2030-01-02" to "6:30").forEach { (date, time) ->
            assertTrue(runCatching { MatchScheduleValidation.parseDateTime(date, time, zone) }.isFailure)
        }
    }

    @Test fun rejectsPastUnalignedAndMissingData() {
        val invalid = listOf(
            draft().copy(fechaMillis = future - 1),
            draft().copy(fechaMillis = future + 60_000),
            draft().copy(rivalNombre = " "),
            draft().copy(rivalNombre = "a".repeat(101)),
            draft().copy(rivalId = "usuarios/persona"),
            draft().copy(condicion = "OTRO"),
            draft().copy(canchaId = "Cancha Ñ"),
            draft().copy(canchaId = "a".repeat(61)),
            draft().copy(ubicacion = ""),
            draft().copy(ubicacion = "a".repeat(201))
        )
        invalid.forEach { assertTrue(runCatching { MatchScheduleValidation.validate(it, future - 1) }.isFailure) }
    }

    @Test fun rejectsAmbiguousAndMissingDaylightSavingTimes() {
        val ny = ZoneId.of("America/New_York")
        listOf("2030-03-10" to "02:30", "2030-11-03" to "01:30").forEach { (date, time) ->
            assertTrue(runCatching { MatchScheduleValidation.parseDateTime(date, time, ny) }.isFailure)
        }
    }

    @Test fun reservesFourHalfHoursForBothResources() {
        val ids = MatchScheduleValidation.reservationIds("equipo-1", "cancha-1", 100)
        assertEquals(8, ids.distinct().size)
        assertEquals("equipo_equipo-1_100", ids.first())
        assertEquals("cancha_cancha-1_103", ids.last())
        assertEquals(120L, MatchScheduleValidation.DURATION_MINUTES)
    }

    @Test fun overlappingSchedulesShareResourceKeysAndAdjacentDoNot() {
        val first = MatchScheduleValidation.reservationIds("e1", "c1", 100).toSet()
        val sameTeam = MatchScheduleValidation.reservationIds("e1", "c2", 103).toSet()
        val sameField = MatchScheduleValidation.reservationIds("e2", "c1", 103).toSet()
        val adjacent = MatchScheduleValidation.reservationIds("e1", "c1", 104).toSet()
        assertTrue(first.intersect(sameTeam).isNotEmpty())
        assertTrue(first.intersect(sameField).isNotEmpty())
        assertTrue(first.intersect(adjacent).isEmpty())
    }

    @Test fun editingCannotReplaceTheRivalIdentity() {
        MatchScheduleValidation.requireSameExternalRival("externo-123", "externo-123")
        listOf(null, "equipo-interno", "externo-otro").forEach {
            assertTrue(runCatching {
                MatchScheduleValidation.requireSameExternalRival(it, "externo-123")
            }.isFailure)
        }
    }

    @Test fun requiresRealNonemptyLineupWithUniqueNumbersAndStarter() {
        val player = LineupCandidate("uid-1", "Nombre confirmado", "7", "Delantero", true, true)
        MatchScheduleValidation.validateLineup(listOf(player))
        val invalid = listOf(emptyList(), listOf(player.copy(titular = false)),
            listOf(player.copy(nombre = "")), listOf(player.copy(numero = "0")),
            listOf(player.copy(posicion = "")), listOf(player.copy(posicion = "texto libre")), listOf(player.copy(nombre = "a".repeat(101))),
            listOf(player.copy(posicion = "a".repeat(101))),
            listOf(player, player.copy(jugadorId = "uid-2")))
        invalid.forEach { assertTrue(runCatching { MatchScheduleValidation.validateLineup(it) }.isFailure) }
        val sixteen = (1..16).map {
            player.copy(jugadorId = "jugador-$it", numero = it.toString(), titular = it <= 11)
        }
        MatchScheduleValidation.validateLineup(sixteen)
        assertTrue(runCatching {
            MatchScheduleValidation.validateLineup(sixteen.take(12).map { it.copy(titular = true) })
        }.isFailure)
        assertTrue(runCatching {
            MatchScheduleValidation.validateLineup(sixteen + player.copy(jugadorId = "jugador-17", numero = "17"))
        }.isFailure)
    }

    @Test fun restoresCurrentLineupAndWarnsAboutInactivePlayers() {
        val first = LineupCandidate("one", "Uno", "1", "Arquero")
        val second = LineupCandidate("two", "Dos", "2", "Defensa")
        val preparation = LineupPreparationPolicy.restore(
            listOf(first, second), listOf("one", "two", "inactive"), listOf("two"),
            "inicial", "inicial"
        )
        assertTrue(preparation.players[0].selected && preparation.players[0].titular)
        assertTrue(preparation.players[1].selected && !preparation.players[1].titular)
        assertEquals(listOf("inactive"), preparation.unavailablePlayerIds)
        assertTrue(!preparation.previousExecution)
    }

    @Test fun previousExecutionIsNotRestoredOrAcceptedForStarting() {
        val player = LineupCandidate("one", "Uno", "1", "Arquero")
        val preparation = LineupPreparationPolicy.restore(
            listOf(player), listOf("one"), emptyList(), "inicial", "new-execution"
        )
        assertTrue(preparation.previousExecution)
        assertTrue(!preparation.players.single().selected)
        assertTrue(preparation.unavailablePlayerIds.isEmpty())
        assertTrue(!LineupPreparationPolicy.canStart(true, "inicial", "new-execution"))
        assertTrue(!LineupPreparationPolicy.canStart(false, "new-execution", "new-execution"))
        assertTrue(!LineupPreparationPolicy.canStart(true, null, "inicial"))
        assertTrue(LineupPreparationPolicy.canStart(true, "new-execution", "new-execution"))
        assertTrue(LineupPreparationPolicy.eligibleIds(true, "inicial", "new-execution", listOf("one")).isEmpty())
        assertTrue(LineupPreparationPolicy.eligibleIds(true, "inicial", null, listOf("one")).isEmpty())
        assertEquals(setOf("one"), LineupPreparationPolicy.eligibleIds(
            true, "new-execution", "new-execution", listOf("one", "one")
        ))
    }
}
