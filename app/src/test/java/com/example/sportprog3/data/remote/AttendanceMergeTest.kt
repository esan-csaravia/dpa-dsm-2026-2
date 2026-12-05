package com.example.sportprog3.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceMergeTest {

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
    fun emptyRosterProducesEmptyAttendanceMap() {
        val roster = emptyList<String>()
        val legacy = listOf(AttendanceRecord(docId = "p1", jugadorId = "p1", estado = "Ausente"))
        val canonical = listOf(AttendanceRecord(docId = "p1", jugadorId = "p1", estado = "Presente"))

        val merged = AttendanceRules.mergeAttendance(roster, legacy, canonical)

        assertTrue(merged.isEmpty())
    }

    @Test
    fun unassignedAcademyOrUnauthenticatedUserBlocksSaving() {
        val canSaveUnassigned = AttendanceRules.isSaveEligible(
            authenticatedUserId = "user-123",
            academyId = "   ",
            selectedSessionId = "sess-1",
            loadedSessionId = "sess-1",
            playerCount = 5,
            isLoading = false,
            isSaving = false,
            loadError = null
        )
        assertFalse(canSaveUnassigned)

        val canSaveUnauthenticated = AttendanceRules.isSaveEligible(
            authenticatedUserId = null,
            academyId = "academia-1",
            selectedSessionId = "sess-1",
            loadedSessionId = "sess-1",
            playerCount = 5,
            isLoading = false,
            isSaving = false,
            loadError = null
        )
        assertFalse(canSaveUnauthenticated)
    }

    @Test
    fun failedLoadOrEmptyRosterBlocksSaving() {
        val canSaveFailed = AttendanceRules.isSaveEligible(
            authenticatedUserId = "user-123",
            academyId = "academia-1",
            selectedSessionId = "sess-1",
            loadedSessionId = "sess-1",
            playerCount = 5,
            isLoading = false,
            isSaving = false,
            loadError = "Error de Firestore"
        )
        assertFalse(canSaveFailed)

        val canSaveEmptyRoster = AttendanceRules.isSaveEligible(
            authenticatedUserId = "user-123",
            academyId = "academia-1",
            selectedSessionId = "sess-1",
            loadedSessionId = "sess-1",
            playerCount = 0,
            isLoading = false,
            isSaving = false,
            loadError = null
        )
        assertFalse(canSaveEmptyRoster)
    }

    @Test
    fun mismatchedLoadedAndSelectedSessionBlocksSaving() {
        val canSaveMismatched = AttendanceRules.isSaveEligible(
            authenticatedUserId = "user-123",
            academyId = "academia-1",
            selectedSessionId = "sess-2",
            loadedSessionId = "sess-1",
            playerCount = 5,
            isLoading = false,
            isSaving = false,
            loadError = null
        )
        assertFalse(canSaveMismatched)
    }

    @Test
    fun validSessionDataAllowsSaving() {
        val canSave = AttendanceRules.isSaveEligible(
            authenticatedUserId = "user-123",
            academyId = "academia-1",
            selectedSessionId = "sess-1",
            loadedSessionId = "sess-1",
            playerCount = 5,
            isLoading = false,
            isSaving = false,
            loadError = null
        )
        assertTrue(canSave)
    }
}
