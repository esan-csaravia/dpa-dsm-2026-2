package com.example.sportprog3.presentation.navigation

import com.example.sportprog3.data.remote.MatchContext
import com.example.sportprog3.data.remote.AcademyTeam

data class NavigationEntry(
    val route: Int,
    val liveMatchChosen: Boolean,
    val match: MatchContext? = null,
    val team: AcademyTeam? = null,
    val preferredMatchTeam: AcademyTeam? = null
)

object NavigationHistory {
    fun push(history: List<NavigationEntry>, current: NavigationEntry, destination: NavigationEntry): List<NavigationEntry> =
        if (current == destination) history else history + current

    fun back(history: List<NavigationEntry>): Pair<List<NavigationEntry>, NavigationEntry>? =
        history.lastOrNull()?.let { history.dropLast(1) to it }
}
