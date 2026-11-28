package com.example.sportprog3.presentation.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SessionPolicyTest {
    @Test
    fun activeStaffRequiresTrustedApproval() {
        for (role in listOf("Entrenador", "Administrador")) {
            assertEquals(SessionMode.PENDING, SessionPolicy.resolve(role, "ACTIVA", false))
            assertEquals(SessionMode.ENABLED, SessionPolicy.resolve(role, "ACTIVA", true))
        }
    }

    @Test
    fun accountStatesDoNotGrantUnverifiedAccess() {
        assertEquals(SessionMode.PENDING, SessionPolicy.resolve("Jugador", null, false))
        assertEquals(SessionMode.RESTRICTED, SessionPolicy.resolve("Jugador", "RESTRINGIDA", false))
        assertEquals(SessionMode.ENABLED, SessionPolicy.resolve("Padre de familia", "ACTIVA", false))
        assertThrows(IllegalStateException::class.java) {
            SessionPolicy.resolve("Jugador", "BLOQUEADA", false)
        }
        assertThrows(IllegalStateException::class.java) {
            SessionPolicy.resolve("Administrador", "RESTRINGIDA", true)
        }
        assertThrows(IllegalStateException::class.java) {
            SessionPolicy.resolve("Jugador", "DESCONOCIDA", false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SessionPolicy.resolve("SuperAdmin", "ACTIVA", true)
        }
    }
}
