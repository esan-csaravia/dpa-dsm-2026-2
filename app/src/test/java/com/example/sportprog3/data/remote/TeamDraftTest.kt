package com.example.sportprog3.data.remote

import com.example.sportprog3.data.remote.TeamRepository.TeamDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TeamDraftTest {
    @Test
    fun `team identity ignores case and repeated spaces`() {
        val draft = TeamDraft.create("  Los   Cedros ", " Sub-16 ", " A ", " Cancha 1 ")
        assertEquals("los cedros|sub-16|a", draft.id)
        assertEquals("Los   Cedros", draft.name)
        assertEquals("Cancha 1", draft.location)
        assertEquals(draft.id, TeamDraft.key("los cedros", "SUB-16", "a"))
    }

    @Test
    fun `team validates required fields and path separators`() {
        assertThrows(IllegalArgumentException::class.java) { TeamDraft.create("Equipo", "", "A", "") }
        assertThrows(IllegalArgumentException::class.java) { TeamDraft.create("Equipo/A", "Sub-16", "", "") }
        assertThrows(IllegalArgumentException::class.java) { TeamDraft.create("Equipo", "Sub|16", "", "") }
        assertThrows(IllegalArgumentException::class.java) { TeamDraft.create("Equipo", "Sub-16", "", "x".repeat(201)) }
    }
}
