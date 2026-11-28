package com.example.sportprog3.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoachAssignmentsTest {
    @Test fun parsesOnlyActiveAssignmentsBelongingToTheSignedInCoach() {
        val path = "academias/otra/equipos/sub16/asignacionesEntrenador/coach"
        assertEquals(CoachAssignment("otra", "sub16"), CoachAssignments.parse(path, "coach", "coach", "ACTIVA"))
        assertNull(CoachAssignments.parse(path, "coach", "otro", "ACTIVA"))
        assertNull(CoachAssignments.parse(path, "coach", "coach", "INACTIVA"))
        assertNull(CoachAssignments.parse(path.replace("/coach", "/otro"), "coach", "coach", "ACTIVA"))
        assertNull(CoachAssignments.parse("academias/otra/asignacionesEntrenador/coach", "coach", "coach", "ACTIVA"))
    }

    @Test fun choosesExplicitAcademyOrExactlyOneAssignedAcademy() {
        val assignments = listOf(CoachAssignment("a", "1"), CoachAssignment("a", "2"))
        assertEquals("a", CoachAssignments.resolveAcademy("", assignments))
        assertEquals("b", CoachAssignments.resolveAcademy(" b ", assignments))
        assertNull(CoachAssignments.resolveAcademy("", emptyList()))
        assertNull(CoachAssignments.resolveAcademy("", assignments + CoachAssignment("b", "3")))
    }
}
