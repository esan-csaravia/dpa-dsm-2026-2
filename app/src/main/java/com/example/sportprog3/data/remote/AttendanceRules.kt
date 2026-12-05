package com.example.sportprog3.data.remote

data class AttendanceRecord(
    val docId: String,
    val jugadorId: String? = null,
    val membresiaId: String? = null,
    val estado: String = ""
)

object AttendanceRules {

    /**
     * Merges legacy ("asistencia") and canonical ("asistencias") records over roster players.
     * Canonical records take precedence over legacy records.
     * Maps player/membership ID to attendance status.
     */
    fun mergeAttendance(
        rosterPlayerIds: List<String>,
        legacyRecords: List<AttendanceRecord>,
        canonicalRecords: List<AttendanceRecord>
    ): Map<String, String> {
        if (rosterPlayerIds.isEmpty()) return emptyMap()

        val result = rosterPlayerIds.associateWith { "Presente" }.toMutableMap()

        // 1. Process legacy records first
        legacyRecords.forEach { doc ->
            val status = doc.estado.trim()
            if (status.isNotBlank()) {
                if (doc.docId in result) result[doc.docId] = status
                doc.jugadorId?.takeIf { it in result }?.let { result[it] = status }
                doc.membresiaId?.takeIf { it in result }?.let { result[it] = status }
            }
        }

        // 2. Process canonical records second (takes precedence)
        canonicalRecords.forEach { doc ->
            val status = doc.estado.trim()
            if (status.isNotBlank()) {
                if (doc.docId in result) result[doc.docId] = status
                doc.jugadorId?.takeIf { it in result }?.let { result[it] = status }
                doc.membresiaId?.takeIf { it in result }?.let { result[it] = status }
            }
        }

        return result
    }

    /**
     * Verifies save eligibility for training attendance.
     */
    fun isSaveEligible(
        authenticatedUserId: String?,
        academyId: String?,
        selectedSessionId: String?,
        loadedSessionId: String?,
        playerCount: Int,
        isLoading: Boolean,
        isSaving: Boolean,
        loadError: String?
    ): Boolean {
        if (authenticatedUserId.isNullOrBlank()) return false
        if (academyId.isNullOrBlank()) return false
        if (selectedSessionId.isNullOrBlank()) return false
        if (loadedSessionId != selectedSessionId) return false
        if (playerCount <= 0) return false
        if (isLoading || isSaving) return false
        if (loadError != null) return false
        return true
    }
}
