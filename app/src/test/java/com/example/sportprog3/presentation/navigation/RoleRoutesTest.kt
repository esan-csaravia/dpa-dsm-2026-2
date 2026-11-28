package com.example.sportprog3.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoleRoutesTest {
    @Test fun eachRoleHasOnlyItsExistingViews() {
        val expected = mapOf(
            AppRole.COACH to setOf(3, 4, 5, 6, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 20, 36),
            AppRole.PLAYER to setOf(37, 6, 15, 17, 18, 20),
            AppRole.PARENT to setOf(38, 6, 7, 15, 17, 18, 20),
            AppRole.ADMIN to setOf(39, 4, 5, 6, 7, 17, 19, 20, 21, 28, 36)
        )
        expected.forEach { (role, ids) ->
            assertEquals(ids, RoleRoutes.available(role).map { it.id }.toSet())
            RoleRoutes.routes.forEach {
                assertEquals(it.id in ids, RoleRoutes.canNavigate(role, it.id))
            }
        }
    }

    @Test fun anonymousUsersCannotOpenDomainViews() {
        assertTrue(RoleRoutes.available(null).isEmpty())
        assertTrue(RoleRoutes.canNavigate(null, 1))
        assertTrue(RoleRoutes.canNavigate(null, 2))
        assertFalse(RoleRoutes.canNavigate(null, 12))
        assertFalse(RoleRoutes.canNavigate(AppRole.COACH, 999))
        assertFalse(RoleRoutes.canNavigate(AppRole.COACH, 1))
    }

    @Test fun roleHomesAreDistinctAndAllowed() {
        assertEquals(4, AppRole.entries.map { it.homeId }.distinct().size)
        AppRole.entries.forEach { assertTrue(RoleRoutes.canNavigate(it, it.homeId)) }
        assertEquals(RoleRoutes.routes.size, RoleRoutes.routes.map { it.id }.distinct().size)
    }

    @Test fun parentAliasesResolveWithoutGrantingUnknownRoles() {
        listOf("Padre de familia", "Padre/Apoderado", "Padre", "Apoderado").forEach {
            assertEquals(AppRole.PARENT, AppRole.fromProfile(it))
        }
        assertNull(AppRole.fromProfile("Operador"))
        assertNull(AppRole.fromProfile(""))
    }
}
