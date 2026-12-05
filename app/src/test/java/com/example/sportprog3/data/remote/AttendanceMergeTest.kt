package com.example.sportprog3.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceMergeTest {

    private val validContext = AttendanceContext(
        userId = "user-123",
        academyId = "academia-1",
        teamId = "equipo-1",
        sessionId = "sess-1"
    )

    /** Calls the production rule; only the argument under test needs to change. */
    private fun eligible(
        current: AttendanceContext? = validContext,
        loaded: AttendanceContext? = validContext,
        canManage: Boolean = true,
        playerCount: Int = 5,
        isLoading: Boolean = false,
        isSaving: Boolean = false,
        loadError: String? = null
    ) = AttendanceRules.isSaveEligible(
        currentContext = current,
        loadedContext = loaded,
        canManage = canManage,
        playerCount = playerCount,
        isLoading = isLoading,
        isSaving = isSaving,
        loadError = loadError
    )

    @Test
    fun canonicalRecordsOverrideLegacyRecords() {
        val roster = listOf("p1", "p2", "p3")
        val legacy = listOf(
            AttendanceRecord(docId = "p1", jugadorId = "p1", estado = "Ausente"),
            AttendanceRecord(docId = "p2", jugadorId = "p2", estado = "Tarde")
        )
        val canonical = listOf(
            AttendanceRecord(docId = "p1", jugadorId = "p1", estado = "Presente")
        )

        val merged = AttendanceRules.mergeAttendance(roster, legacy, canonical)

        assertEquals("Presente", merged["p1"])
        assertEquals("Tarde", merged["p2"])
        assertEquals("Presente", merged["p3"])
    }

    @Test
    fun legacyRecordMatchesRosterByEitherJugadorIdOrMembresiaId() {
        val roster = listOf("m1", "m2")
        val legacy = listOf(
            AttendanceRecord(docId = "x1", jugadorId = "m1", membresiaId = null, estado = "Ausente"),
            AttendanceRecord(docId = "x2", jugadorId = null, membresiaId = "m2", estado = "Tarde")
        )

        val merged = AttendanceRules.mergeAttendance(roster, legacy, emptyList())

        assertEquals("Ausente", merged["m1"])
        assertEquals("Tarde", merged["m2"])
    }

    @Test
    fun emptyRosterProducesEmptyAttendanceMap() {
        val roster = emptyList<String>()
        val legacy = listOf(AttendanceRecord(docId = "p1", jugadorId = "p1", estado = "Ausente"))
        val canonical = listOf(AttendanceRecord(docId = "p1", jugadorId = "p1", estado = "Presente"))

        val merged = AttendanceRules.mergeAttendance(roster, legacy, canonical)

        assertTrue(merged.isEmpty())
    }

    @Test
    fun unassignedAcademyOrUnauthenticatedUserBlocksSaving() {
        val unassigned = validContext.copy(academyId = "  ")
        assertFalse(eligible(current = unassigned, loaded = unassigned))
        assertFalse(eligible(current = null))
        assertFalse(eligible(current = validContext.copy(userId = ""), loaded = validContext.copy(userId = "")))
    }

    @Test
    fun failedLoadOrEmptyRosterBlocksSaving() {
        assertFalse(eligible(loadError = "Error de Firestore"))
        assertFalse(eligible(playerCount = 0))
    }

    @Test
    fun missingLoadedContextBlocksSaving() {
        // Incomplete load (e.g. legacy read failed) leaves loadedContext null.
        assertFalse(eligible(loaded = null))
    }

    @Test
    fun anyMismatchedContextFieldBlocksSaving() {
        assertFalse(eligible(loaded = validContext.copy(userId = "other-user")))
        assertFalse(eligible(loaded = validContext.copy(academyId = "academia-other")))
        assertFalse(eligible(loaded = validContext.copy(teamId = "equipo-other")))
        assertFalse(eligible(loaded = validContext.copy(sessionId = "sess-old")))
    }

    @Test
    fun loadingOrSavingBlocksSaving() {
        assertFalse(eligible(isLoading = true))
        assertFalse(eligible(isSaving = true))
    }

    @Test
    fun nonManagerCannotSave() {
        assertFalse(eligible(canManage = false))
    }

    @Test
    fun teamManagementPolicyIsSharedWithTrainingSessions() {
        assertTrue(TrainingRepository.canManageRole("Entrenador"))
        assertTrue(TrainingRepository.canManageRole("administrador"))
        assertFalse(TrainingRepository.canManageRole("Jugador"))
        assertFalse(TrainingRepository.canManageRole("Padre"))
        assertFalse(TrainingRepository.canManageRole(""))
    }

    @Test
    fun validContextAllowsSaving() {
        assertTrue(eligible())
    }
}
