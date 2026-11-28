package com.example.sportprog3.presentation.navigation

import com.example.sportprog3.data.remote.MatchContext
import com.example.sportprog3.data.remote.AcademyTeam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavigationHistoryTest {
    @Test fun preservesLiveSelectionWhenReturningFromEvents() {
        val selector = NavigationEntry(12, false)
        val match = MatchContext("academy", "team", "match")
        val live = NavigationEntry(12, true, match)
        val events = NavigationEntry(14, true, match)
        val history = NavigationHistory.push(NavigationHistory.push(emptyList(), selector, live), live, events)
        val (remaining, restored) = NavigationHistory.back(history)!!
        assertEquals(live, restored)
        assertEquals(match, restored.match)
        assertEquals(selector, NavigationHistory.back(remaining)!!.second)
    }

    @Test fun avoidsDuplicateEntriesAndHandlesEmptyHistory() {
        val current = NavigationEntry(4, false)
        assertEquals(emptyList<NavigationEntry>(), NavigationHistory.push(emptyList(), current, current))
        assertNull(NavigationHistory.back(emptyList()))
    }

    @Test fun preservesRosterTeamAndScheduleContext() {
        val team = AcademyTeam("academy", "team", "Equipo", "Sub-15")
        val roster = NavigationEntry(5, false, team = team)
        val schedule = NavigationEntry(36, false, preferredMatchTeam = team)
        val history = NavigationHistory.push(emptyList(), roster, schedule)
        assertEquals(team, NavigationHistory.back(history)!!.second.team)
    }
}
