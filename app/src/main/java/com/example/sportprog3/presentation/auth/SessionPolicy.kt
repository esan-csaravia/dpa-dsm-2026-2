package com.example.sportprog3.presentation.auth

enum class SessionMode {
    ENABLED,
    RESTRICTED,
    PENDING
}

object SessionPolicy {
    fun resolve(
        role: String,
        accountState: String?,
        approvedOrganizationRole: Boolean
    ): SessionMode {
        require(role in setOf("Administrador", "Entrenador", "Jugador", "Padre de familia", "Padre/Apoderado", "Padre", "Apoderado")) {
            "Tu perfil tiene un rol no reconocido."
        }
        return when (accountState) {
            null -> SessionMode.PENDING
            "BLOQUEADA" -> throw IllegalStateException("Tu cuenta está bloqueada. Contacta al administrador.")
            "RESTRINGIDA" -> {
                check(role == "Jugador") { "El estado de tu cuenta no permite acceder. Contacta al administrador." }
                SessionMode.RESTRICTED
            }
            "ACTIVA" -> {
                if (role in setOf("Administrador", "Entrenador") && !approvedOrganizationRole) {
                    SessionMode.PENDING
                } else {
                    SessionMode.ENABLED
                }
            }
            else -> throw IllegalStateException("El estado de tu cuenta no es válido. Contacta al administrador.")
        }
    }
}
