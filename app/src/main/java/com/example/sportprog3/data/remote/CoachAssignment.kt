package com.example.sportprog3.data.remote

data class CoachAssignment(val academyId: String, val teamId: String)

object CoachAssignments {
    fun parse(path: String, uid: String, coachUid: String?, state: String?): CoachAssignment? {
        val parts = path.split('/')
        if (state != "ACTIVA" || coachUid != uid || parts.size != 6 ||
            parts[0] != "academias" || parts[1].isBlank() ||
            parts[2] != "equipos" || parts[3].isBlank() ||
            parts[4] != "asignacionesEntrenador" || parts[5] != uid
        ) return null
        return CoachAssignment(parts[1], parts[3])
    }

    fun resolveAcademy(profileAcademy: String, assignments: List<CoachAssignment>): String? {
        val selected = profileAcademy.trim()
        if (selected.isNotEmpty()) return selected
        return assignments.map { it.academyId }.distinct().singleOrNull()
    }
}
