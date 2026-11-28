package com.example.sportprog3.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerPositionsTest {
    @Test
    fun canonicalPositionsAndLegacyAliases() {
        assertEquals(listOf("Portero", "Defensa", "Mediocampo", "Delantero"), PlayerPositions.values)
        assertEquals("Portero", PlayerPositions.normalize(" arquero "))
        assertEquals("Mediocampo", PlayerPositions.normalize("Mediocampista"))
        assertEquals("Defensa", PlayerPositions.normalize("Defensor"))
        assertEquals("Delantero", PlayerPositions.normalize("DELANTERO"))
        assertNull(PlayerPositions.normalize("texto libre"))
        assertNull(PlayerPositions.normalize(null))
    }
}
