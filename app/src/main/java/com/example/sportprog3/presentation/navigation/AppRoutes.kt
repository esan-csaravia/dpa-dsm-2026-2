package com.example.sportprog3.presentation.navigation

import com.example.sportprog3.data.remote.AcademyTeam
import com.example.sportprog3.data.remote.MatchContext
import com.example.sportprog3.presentation.auth.SessionMode
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Route table for Navigation Compose. Every legacy screen id (see [RoleRoutes]) maps to one
 * string route. Team and match context travel as optional query arguments so that each
 * back-stack entry restores its own context.
 */
object AppRoutes {
    const val AUTH_GRAPH = "auth"
    const val MAIN_GRAPH = "main"
    const val BLOCKED = "session/blocked"

    const val ARG_TEAM_ACADEMY = "tAcademy"
    const val ARG_TEAM_ID = "tId"
    const val ARG_TEAM_NAME = "tName"
    const val ARG_TEAM_SEASON = "tSeason"
    const val ARG_TEAM_COACH = "tCoach"
    const val ARG_TEAM_COUNT = "tCount"
    const val ARG_MATCH_ACADEMY = "mAcademy"
    const val ARG_MATCH_TEAM = "mTeam"
    const val ARG_MATCH_ID = "mMatch"

    val teamArgs = listOf(ARG_TEAM_ACADEMY, ARG_TEAM_ID, ARG_TEAM_NAME, ARG_TEAM_SEASON, ARG_TEAM_COACH, ARG_TEAM_COUNT)
    val matchArgs = listOf(ARG_MATCH_ACADEMY, ARG_MATCH_TEAM, ARG_MATCH_ID)

    private val base = mapOf(
        1 to "auth/login", 2 to "auth/register",
        3 to "main/home/coach", 37 to "main/home/player", 38 to "main/home/parent", 39 to "main/home/admin",
        28 to "main/admin/coach-approval",
        4 to "main/teams", 5 to "main/teams/roster", 6 to "main/teams/player-profile", 7 to "main/teams/fees",
        8 to "main/training/plan", 9 to "main/training/attendance",
        10 to "main/match/callups", 11 to "main/match/lineup", 12 to "main/match/live",
        13 to "main/match/event-form", 14 to "main/match/events", 15 to "main/match/stats",
        16 to "main/match/summary", 36 to "main/match/schedule",
        17 to "main/community/posts", 18 to "main/community/tryouts", 19 to "main/community/moderation",
        20 to "main/community/inbox", 21 to "main/admin/event-catalog"
    )

    private val teamRoutes = setOf(5, 11, 36)
    private val matchRoutes = setOf(12, 13, 14)

    /** Arguments declared by the destination for [id]. */
    fun argsFor(id: Int): List<String> = when (id) {
        in teamRoutes -> teamArgs
        in matchRoutes -> matchArgs
        else -> emptyList()
    }

    /** Pattern registered in the NavHost (with `{placeholders}`). */
    fun pattern(id: Int): String {
        val path = base.getValue(id)
        val args = argsFor(id)
        return if (args.isEmpty()) path else path + "?" + args.joinToString("&") { "$it={$it}" }
    }

    /** Concrete route without context. */
    fun route(id: Int): String = base.getValue(id)

    /** Screen id for a pattern or concrete route, null if unknown (graphs, blocked...). */
    fun idOf(route: String?): Int? {
        val path = route?.substringBefore('?') ?: return null
        return base.entries.firstOrNull { it.value == path }?.key
    }

    fun allIds(): Set<Int> = base.keys

    /**
     * Screens without context arguments are unique: navigating to one that is already on the
     * back stack returns to it instead of stacking a duplicate.
     */
    fun reusesExistingEntry(id: Int): Boolean = argsFor(id).isEmpty()

    fun homeRoute(role: AppRole): String = route(role.homeId)

    /** Where a freshly authenticated session must land. */
    fun startDestination(role: AppRole?, mode: SessionMode): String = when {
        role == null -> route(1)
        mode != SessionMode.ENABLED -> BLOCKED
        else -> homeRoute(role)
    }

    fun withTeam(id: Int, team: AcademyTeam?): String {
        if (team == null) return route(id)
        return build(id, mapOf(
            ARG_TEAM_ACADEMY to team.academyId, ARG_TEAM_ID to team.id, ARG_TEAM_NAME to team.name,
            ARG_TEAM_SEASON to team.season, ARG_TEAM_COACH to team.coachName,
            ARG_TEAM_COUNT to team.playerCount?.toString()
        ))
    }

    fun withMatch(id: Int, match: MatchContext?): String {
        if (match == null) return route(id)
        return build(id, mapOf(
            ARG_MATCH_ACADEMY to match.academiaId, ARG_MATCH_TEAM to match.equipoId, ARG_MATCH_ID to match.partidoId
        ))
    }

    fun parseTeam(arg: (String) -> String?): AcademyTeam? {
        val academy = arg(ARG_TEAM_ACADEMY).orEmpty()
        val id = arg(ARG_TEAM_ID).orEmpty()
        if (academy.isBlank() || id.isBlank()) return null
        return AcademyTeam(
            academyId = academy, id = id, name = arg(ARG_TEAM_NAME).orEmpty(),
            season = arg(ARG_TEAM_SEASON).orEmpty(), playerCount = arg(ARG_TEAM_COUNT)?.toIntOrNull(),
            coachName = arg(ARG_TEAM_COACH)
        )
    }

    fun parseMatch(arg: (String) -> String?): MatchContext? {
        val academy = arg(ARG_MATCH_ACADEMY).orEmpty()
        val team = arg(ARG_MATCH_TEAM).orEmpty()
        val match = arg(ARG_MATCH_ID).orEmpty()
        if (academy.isBlank() || team.isBlank() || match.isBlank()) return null
        return MatchContext(academy, team, match)
    }

    private fun build(id: Int, values: Map<String, String?>): String {
        val query = values.filterValues { !it.isNullOrEmpty() }
            .entries.joinToString("&") { "${it.key}=${encode(it.value!!)}" }
        return if (query.isEmpty()) route(id) else route(id) + "?" + query
    }

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    fun decode(value: String): String = URLDecoder.decode(value, "UTF-8")
}

/** Result of asking whether a navigation request may proceed. */
sealed interface NavDecision {
    data object Allow : NavDecision
    data class Redirect(val route: String, val message: String? = null) : NavDecision
    data class Deny(val message: String) : NavDecision
}

/** Pure guard logic combining [RoleRoutes] permissions with [SessionMode]. */
object NavigationPolicy {
    const val MSG_ROLE = "Esta vista no está disponible para tu rol."
    const val MSG_MATCH_FIRST = "Selecciona primero un partido autorizado."

    fun decide(role: AppRole?, mode: SessionMode, targetId: Int, liveMatchChosen: Boolean): NavDecision {
        if (role == null) {
            return if (targetId in 1..2) NavDecision.Allow
            else NavDecision.Redirect(AppRoutes.route(1))
        }
        if (mode != SessionMode.ENABLED) return NavDecision.Redirect(AppRoutes.BLOCKED)
        if (!RoleRoutes.canNavigate(role, targetId)) return NavDecision.Deny(MSG_ROLE)
        if (targetId in setOf(13, 14) && !liveMatchChosen) {
            return NavDecision.Redirect(AppRoutes.route(12), MSG_MATCH_FIRST)
        }
        return NavDecision.Allow
    }

    /**
     * True when a restored back stack shows an authenticated destination (main screens or the
     * blocked screen) although no in-memory session exists, e.g. after Activity recreation.
     */
    fun mustReturnToLogin(role: AppRole?, route: String?): Boolean =
        role == null && route != null && !route.startsWith("auth/")

    /** True when the bars and drawer should be visible for the given destination route. */
    fun showsChrome(route: String?): Boolean = AppRoutes.idOf(route)?.let { it !in 1..2 } ?: false
}
