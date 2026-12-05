package com.example.sportprog3.presentation.navigation

import com.example.sportprog3.data.remote.AcademyTeam
import com.example.sportprog3.data.remote.MatchContext
import com.example.sportprog3.data.remote.MatchSelection
import com.example.sportprog3.presentation.auth.SessionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationPolicyTest {
    @Test fun everyLegacyRouteHasUniqueNavigationRoute() {
        val ids = RoleRoutes.routes.map { it.id }.toSet()
        assertEquals(ids, AppRoutes.allIds())
        val patterns = ids.map { AppRoutes.pattern(it) }
        assertEquals(patterns.size, patterns.toSet().size)
        ids.forEach { assertEquals(it, AppRoutes.idOf(AppRoutes.pattern(it))) }
    }

    @Test fun eachRoleStartsOnItsOwnHome() {
        assertEquals("main/home/coach", AppRoutes.startDestination(AppRole.COACH, SessionMode.ENABLED))
        assertEquals("main/home/player", AppRoutes.startDestination(AppRole.PLAYER, SessionMode.ENABLED))
        assertEquals("main/home/parent", AppRoutes.startDestination(AppRole.PARENT, SessionMode.ENABLED))
        assertEquals("main/home/admin", AppRoutes.startDestination(AppRole.ADMIN, SessionMode.ENABLED))
        AppRole.entries.forEach {
            assertEquals(it.homeId, AppRoutes.idOf(AppRoutes.startDestination(it, SessionMode.ENABLED)))
        }
    }

    @Test fun anonymousUserStartsOnLoginAndCannotReachMainRoutes() {
        assertEquals("auth/login", AppRoutes.startDestination(null, SessionMode.ENABLED))
        assertEquals(NavDecision.Allow, NavigationPolicy.decide(null, SessionMode.ENABLED, 1, false))
        assertEquals(NavDecision.Allow, NavigationPolicy.decide(null, SessionMode.ENABLED, 2, false))
        RoleRoutes.routes.map { it.id }.filter { it !in 1..2 }.forEach {
            assertEquals(NavDecision.Redirect("auth/login"), NavigationPolicy.decide(null, SessionMode.ENABLED, it, false))
        }
    }

    @Test fun pendingAndRestrictedSessionsAreSentToBlockedDestination() {
        assertEquals(AppRoutes.BLOCKED, AppRoutes.startDestination(AppRole.COACH, SessionMode.PENDING))
        assertEquals(AppRoutes.BLOCKED, AppRoutes.startDestination(AppRole.PLAYER, SessionMode.RESTRICTED))
        listOf(SessionMode.PENDING, SessionMode.RESTRICTED).forEach { mode ->
            AppRole.entries.forEach { role ->
                RoleRoutes.available(role).forEach {
                    assertEquals(
                        NavDecision.Redirect(AppRoutes.BLOCKED),
                        NavigationPolicy.decide(role, mode, it.id, true)
                    )
                }
            }
        }
    }

    @Test fun enabledRolesOnlyAllowTheirOwnRoutes() {
        AppRole.entries.forEach { role ->
            val allowed = RoleRoutes.available(role).map { it.id }.toSet()
            RoleRoutes.routes.map { it.id }.filter { it !in 1..2 }.forEach { id ->
                val decision = NavigationPolicy.decide(role, SessionMode.ENABLED, id, true)
                if (id in allowed) assertEquals("$role $id", NavDecision.Allow, decision)
                else assertEquals("$role $id", NavDecision.Deny(NavigationPolicy.MSG_ROLE), decision)
            }
            // authenticated users never return to the auth screens through navigation
            assertTrue(NavigationPolicy.decide(role, SessionMode.ENABLED, 1, true) is NavDecision.Deny)
        }
    }

    @Test fun playersAndParentsCannotOpenOperatorOrAdminRoutes() {
        listOf(AppRole.PLAYER, AppRole.PARENT).forEach { role ->
            listOf(12, 13, 14, 28, 21, 39, 3).forEach {
                assertTrue(NavigationPolicy.decide(role, SessionMode.ENABLED, it, true) is NavDecision.Deny)
            }
        }
    }

    @Test fun eventScreensRequireAChosenMatch() {
        assertEquals(
            NavDecision.Redirect("main/match/live", NavigationPolicy.MSG_MATCH_FIRST),
            NavigationPolicy.decide(AppRole.COACH, SessionMode.ENABLED, 13, false)
        )
        assertEquals(
            NavDecision.Redirect("main/match/live", NavigationPolicy.MSG_MATCH_FIRST),
            NavigationPolicy.decide(AppRole.COACH, SessionMode.ENABLED, 14, false)
        )
        assertEquals(NavDecision.Allow, NavigationPolicy.decide(AppRole.COACH, SessionMode.ENABLED, 13, true))
    }

    @Test fun chromeIsHiddenOnAuthAndBlockedDestinations() {
        assertTrue(!NavigationPolicy.showsChrome("auth/login"))
        assertTrue(!NavigationPolicy.showsChrome("auth/register"))
        assertTrue(!NavigationPolicy.showsChrome(AppRoutes.BLOCKED))
        assertTrue(!NavigationPolicy.showsChrome(null))
        assertTrue(NavigationPolicy.showsChrome(AppRoutes.pattern(12)))
    }

    @Test fun teamContextSurvivesRouteRoundTrip() {
        val team = AcademyTeam("acad/emia", "team 1", "Los Cedros & Co", "Sub-15 ñ", 14, "Ana López")
        val route = AppRoutes.withTeam(5, team)
        assertEquals(5, AppRoutes.idOf(route))
        assertEquals(team, AppRoutes.parseTeam(queryOf(route)))
        assertNull(AppRoutes.parseTeam { null })
        assertEquals("main/teams/roster", AppRoutes.withTeam(5, null))
    }

    @Test fun matchContextSurvivesRouteRoundTrip() {
        val match = MatchContext("academia-demo", "los-cedros", "partido-001")
        val route = AppRoutes.withMatch(12, match)
        assertEquals(12, AppRoutes.idOf(route))
        assertEquals(match, AppRoutes.parseMatch(queryOf(route)))
        assertNull(AppRoutes.parseMatch { null })
        assertEquals("main/match/live", AppRoutes.withMatch(12, null))
    }

    @Test fun genuinelyPendingCoachIsBlockedWhileApprovedCoachReachesHome() {
        // Active account but staff role not approved (no approved membership or assignment).
        val pending = com.example.sportprog3.presentation.auth.SessionPolicy.resolve("Entrenador", "ACTIVA", false)
        assertEquals(SessionMode.PENDING, pending)
        assertEquals(AppRoutes.BLOCKED, AppRoutes.startDestination(AppRole.COACH, pending))
        assertEquals(NavDecision.Redirect(AppRoutes.BLOCKED), NavigationPolicy.decide(AppRole.COACH, pending, 3, true))
        // Same account once an administrator approved the role.
        val approved = com.example.sportprog3.presentation.auth.SessionPolicy.resolve("Entrenador", "ACTIVA", true)
        assertEquals("main/home/coach", AppRoutes.startDestination(AppRole.COACH, approved))
    }

    @Test fun restoredAuthenticatedRouteWithoutSessionReturnsToLogin() {
        // Activity recreation restores the back stack but not the in-memory session.
        RoleRoutes.routes.map { it.id }.filter { it !in 1..2 }.forEach {
            assertTrue(NavigationPolicy.mustReturnToLogin(null, AppRoutes.pattern(it)))
        }
        assertTrue(NavigationPolicy.mustReturnToLogin(null, AppRoutes.BLOCKED))
        assertTrue(!NavigationPolicy.mustReturnToLogin(null, "auth/login"))
        assertTrue(!NavigationPolicy.mustReturnToLogin(null, "auth/register"))
        assertTrue(!NavigationPolicy.mustReturnToLogin(null, null))
        AppRole.entries.forEach {
            assertTrue(!NavigationPolicy.mustReturnToLogin(it, AppRoutes.pattern(it.homeId)))
        }
    }

    @Test fun onlyContextFreeScreensAreReusedInTheBackStack() {
        listOf(3, 4, 8, 9, 10, 15, 20).forEach { assertTrue(AppRoutes.reusesExistingEntry(it)) }
        listOf(5, 11, 12, 13, 14, 36).forEach { assertTrue(!AppRoutes.reusesExistingEntry(it)) }
    }

    @Test fun matchSelectionResetForgetsPreviousSession() {
        MatchSelection.select(MatchContext("other-academy", "other-team", "other-match"))
        MatchSelection.reset()
        assertEquals(MatchSelection.DEFAULT, MatchSelection.current.value)
    }

    private fun queryOf(route: String): (String) -> String? {
        val query = route.substringAfter('?', "")
        val values = query.split('&').filter { it.isNotEmpty() }
            .associate { it.substringBefore('=') to AppRoutes.decode(it.substringAfter('=')) }
        return { values[it] }
    }
}
