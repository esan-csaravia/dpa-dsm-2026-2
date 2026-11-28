package com.example.sportprog3.presentation.navigation

enum class AppRole(val label: String, val homeId: Int) {
    COACH("Entrenador", 3),
    PLAYER("Jugador", 37),
    PARENT("Padre de familia", 38),
    ADMIN("Administrador", 39);

    companion object {
        fun fromProfile(value: String): AppRole? = when (value.trim()) {
            "Entrenador" -> COACH
            "Jugador" -> PLAYER
            "Padre de familia", "Padre/Apoderado", "Padre", "Apoderado" -> PARENT
            "Administrador" -> ADMIN
            else -> null
        }
    }
}

data class PrototypeRoute(
    val id: Int,
    val title: String,
    val group: String,
    val roles: Set<AppRole>,
    val prototype: Boolean = false
)

object RoleRoutes {
    private val all = AppRole.entries.toSet()
    private val staff = setOf(AppRole.COACH, AppRole.ADMIN)
    private val coach = setOf(AppRole.COACH)
    private val admin = setOf(AppRole.ADMIN)
    private val sportingReaders = setOf(AppRole.COACH, AppRole.PLAYER, AppRole.PARENT)

    val routes = listOf(
        PrototypeRoute(1, "Iniciar sesión", "Cuenta", emptySet()),
        PrototypeRoute(2, "Crear cuenta y elegir rol", "Cuenta", emptySet()),
        PrototypeRoute(3, "Inicio del entrenador", "Inicio", coach),
        PrototypeRoute(37, "Inicio del jugador", "Inicio", setOf(AppRole.PLAYER)),
        PrototypeRoute(38, "Inicio del padre/apoderado", "Inicio", setOf(AppRole.PARENT)),
        PrototypeRoute(39, "Inicio del administrador", "Inicio", admin),
        PrototypeRoute(4, "Equipos y categorías", "Equipo", staff),
        PrototypeRoute(5, "Plantel de jugadores", "Equipo", staff),
        PrototypeRoute(6, "Perfil del jugador", "Perfil", all),
        PrototypeRoute(7, "Mensualidades", "Administración", setOf(AppRole.PARENT, AppRole.ADMIN)),
        PrototypeRoute(8, "Plan de entrenamiento y biblioteca", "Entrenamiento", coach),
        PrototypeRoute(9, "Asistencia a entrenamientos", "Entrenamiento", coach),
        PrototypeRoute(10, "Convocatorias de partidos", "Partido", coach),
        PrototypeRoute(11, "Alineación inicial", "Partido", coach),
        PrototypeRoute(12, "Operador · partido en vivo", "Partido", coach),
        PrototypeRoute(13, "Registrar evento", "Partido", coach),
        PrototypeRoute(14, "Eventos registrados", "Partido", coach),
        PrototypeRoute(15, "Estadísticas acumuladas", "Partido", sportingReaders),
        PrototypeRoute(16, "Crónica con IA", "Partido", coach),
        PrototypeRoute(17, "Comunidad y publicaciones", "Comunidad", all),
        PrototypeRoute(18, "Pruebas y convocatorias abiertas", "Comunidad", sportingReaders),
        PrototypeRoute(19, "Moderación de contenido", "Administración", admin),
        PrototypeRoute(20, "Avisos y notificaciones", "Comunidad", all),
        PrototypeRoute(21, "Catálogo de eventos", "Administración", admin),
        PrototypeRoute(28, "Aprobación de entrenadores", "Administración", admin),
        PrototypeRoute(36, "Programar y seleccionar partido", "Partido", staff)
    )

    fun available(role: AppRole?): List<PrototypeRoute> =
        routes.filter { role != null && role in it.roles }

    fun canNavigate(role: AppRole?, id: Int): Boolean =
        if (id in 1..2) role == null else available(role).any { it.id == id }

    fun title(route: PrototypeRoute, role: AppRole?): String =
        if (route.id == 36 && role == AppRole.COACH) "Seleccionar partido y preparar alineación"
        else route.title
}
