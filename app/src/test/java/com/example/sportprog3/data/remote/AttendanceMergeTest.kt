package com.example.sportprog3.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceMergeTest {

    data class AttendanceDoc(
        val docId: String,
        val jugadorId: String?,
        val estado: String
    )

    private fun mergeAttendanceRecords(
        legacyRecords: List<AttendanceDoc>,
        canonicalRecords: List<AttendanceDoc>,
        rosterPlayerIds: List<String>
    ): Map<String, String> {
        val result = rosterPlayerIds.associateWith { "Presente" }.toMutableMap()

        // 1. Process legacy records first
        legacyRecords.forEach { doc ->
            if (doc.estado.isNotBlank()) {
                if (doc.docId in result) result[doc.docId] = doc.estado
                if (doc.jugadorId != null && doc.jugadorId in result) result[doc.jugadorId] = doc.estado
            }
        }

        // 2. Process canonical records second (takes precedence over legacy)
        canonicalRecords.forEach { doc ->
            if (doc.estado.isNotBlank()) {
                if (doc.docId in result) result[doc.docId] = doc.estado
                if (doc.jugadorId != null && doc.jugadorId in result) result[doc.jugadorId] = doc.estado
            }
        }

        return result
    }

    @Test
    fun canonicalRecordsOverrideLegacyRecords() {
        val roster = listOf("p1", "p2", "p3")
        val legacy = listOf(AttendanceDoc("p1", "p1", "Ausente"), AttendanceDoc("p2", "p2", "Tarde"))
        val canonical = listOf(AttendanceDoc("p1", "p1", "Presente")) // Overrides legacy Ausente for p1

        val merged = mergeAttendanceRecords(legacy, canonical, roster)

        assertEquals("Presente", merged["p1"])
        assertEquals("Tarde", merged["p2"])
        assertEquals("Presente", merged["p3"])
    }

    @Test
    fun emptyRosterProducesEmptyAttendanceMap() {
        val roster = emptyList<String>()
        val legacy = listOf(AttendanceDoc("p1", "p1", "Ausente"))
        val canonical = listOf(AttendanceDoc("p1", "p1", "Presente"))

        val merged = mergeAttendanceRecords(legacy, canonical, roster)

        assertTrue(merged.isEmpty())
    }

    @Test
    fun unassignedAcademyBlocksSaving() {
        fun isSaveEnabled(academyId: String, loadError: String?, activeSession: Boolean, saving: Boolean, loading: Boolean, count: Int): Boolean {
            return activeSession && !saving && !loading && loadError == null && academyId.isNotBlank() && count > 0
        }

        assertFalse(isSaveEnabled(academyId = "  ", loadError = null, activeSession = true, saving = false, loading = false, count = 5))
        assertFalse(isSaveEnabled(academyId = "academia-1", loadError = "Error", activeSession = true, saving = false, loading = false, count = 5))
        assertFalse(isSaveEnabled(academyId = "academia-1", loadError = null, activeSession = true, saving = false, loading = false, count = 0))
        assertTrue(isSaveEnabled(academyId = "academia-1", loadError = null, activeSession = true, saving = false, loading = false, count = 5))
    }
}
