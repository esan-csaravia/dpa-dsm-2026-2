package com.example.sportprog3.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class AcademyTeam(
    val academyId: String,
    val id: String,
    val name: String,
    val season: String,
    val playerCount: Int? = null,
    val coachName: String? = null
)

data class TeamDirectoryState(
    val academyId: String = "",
    val academyName: String = "",
    val canCreate: Boolean = false,
    val loading: Boolean = true,
    val teams: List<AcademyTeam> = emptyList(),
    val error: String? = null
)

data class TeamPlayer(
    val id: String,
    val name: String,
    val number: String,
    val detail: String
)

object TeamRepository {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val firestore by lazy { FirebaseFirestore.getInstance() }

    fun observeTeams(onChanged: (TeamDirectoryState) -> Unit): () -> Unit {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            onChanged(TeamDirectoryState(loading = false, error = "Inicia sesión para consultar los equipos de tu academia."))
            return {}
        }

        var stopped = false
        var academyId = ""
        var academyName = ""
        var canCreate = false
        var observedRole = ""
        var observedProfileAcademy = ""
        var teams = emptyList<AcademyTeam>()
        var academyListener: ListenerRegistration? = null
        var teamsListener: ListenerRegistration? = null
        val assignedTeamListeners = mutableListOf<ListenerRegistration>()
        val playerListeners = mutableListOf<ListenerRegistration>()

        fun emit(loading: Boolean = false, error: String? = null) {
            if (!stopped) {
                onChanged(
                    TeamDirectoryState(
                        academyId = academyId,
                        academyName = academyName,
                        canCreate = canCreate,
                        loading = loading,
                        teams = teams,
                        error = error
                    )
                )
            }
        }

        fun removeTeamListeners() {
            teamsListener?.remove()
            teamsListener = null
            assignedTeamListeners.forEach(ListenerRegistration::remove)
            assignedTeamListeners.clear()
            playerListeners.forEach(ListenerRegistration::remove)
            playerListeners.clear()
        }

        fun updateTeams(documents: List<DocumentSnapshot>) {
            playerListeners.forEach(ListenerRegistration::remove)
            playerListeners.clear()
            teams = documents.filter { it.exists() && it.getString("estado") == "ACTIVO" }.map { document ->
                val category = document.getString("categoria").orEmpty()
                val division = document.getString("division").orEmpty()
                val details = listOf(category, division).filter(String::isNotBlank).joinToString(" ")
                val initialCoach = document.getString("entrenadorPrincipalNombre")
                    ?: if (document.getString("entrenadorPrincipalUid").isNullOrBlank()) "Sin DT asignado" else null

                AcademyTeam(
                    academyId = academyId,
                    id = document.id,
                    name = document.getString("nombre") ?: document.getString("name") ?: document.id,
                    season = details.ifBlank { document.getString("temporada").orEmpty() },
                    coachName = initialCoach
                )
            }.sortedWith(compareBy({ it.name.lowercase() }, { it.season.lowercase() }))
            emit()

            teams.forEach { team ->
                // 1. Listen for player count
                val playerListener = firestore.collection("academias").document(academyId)
                    .collection("equipos").document(team.id)
                    .collection("membresiasEquipo").whereEqualTo("estado", "ACTIVA")
                    .addSnapshotListener { players, error ->
                        if (stopped) return@addSnapshotListener
                        if (error != null) {
                            emit(error = "No se pudo contar el plantel de ${team.name}: ${error.localizedMessage ?: "error de Firestore"}")
                        } else if (players != null) {
                            teams = teams.map {
                                if (it.id == team.id) it.copy(playerCount = players.size()) else it
                            }
                            emit()
                        }
                    }

                // 2. Listen to team document for coach assignment changes
                val teamDocListener = firestore.collection("academias").document(academyId)
                    .collection("equipos").document(team.id)
                    .addSnapshotListener { snapshot, error ->
                        if (stopped || snapshot == null || !snapshot.exists()) return@addSnapshotListener
                        val pUid = snapshot.getString("entrenadorPrincipalUid").orEmpty().trim()
                        val pName = snapshot.getString("entrenadorPrincipalNombre")
                        if (pUid.isBlank()) {
                            teams = teams.map { if (it.id == team.id) it.copy(coachName = "Sin DT asignado") else it }
                            emit()
                        } else if (!pName.isNullOrBlank()) {
                            teams = teams.map { if (it.id == team.id) it.copy(coachName = pName) else it }
                            emit()
                        } else {
                            firestore.collection("usuarios").document(pUid).get().addOnSuccessListener { uDoc ->
                                if (stopped) return@addOnSuccessListener
                                val name = if (uDoc.exists()) {
                                    listOfNotNull(uDoc.getString("nombre"), uDoc.getString("apellidos")).joinToString(" ").trim()
                                        .ifBlank { "Coach (${pUid.take(8)})" }
                                } else "Coach asignado"
                                teams = teams.map { if (it.id == team.id) it.copy(coachName = name) else it }
                                emit()
                            }
                        }
                    }

                playerListeners += playerListener
                playerListeners += teamDocListener
            }
        }

        val userListener = firestore.collection("usuarios").document(uid)
            .addSnapshotListener { user, userError ->
                if (stopped) return@addSnapshotListener
                if (userError != null) {
                    emit(error = "No se pudo consultar tu academia: ${userError.localizedMessage ?: "error de Firestore"}")
                    return@addSnapshotListener
                }
                if (user == null || !user.exists()) {
                    emit(loading = false, error = "No se encontró el perfil del usuario.")
                    return@addSnapshotListener
                }

                val role = user.getString("rol")
                val resolvedAcademyId = user.getString("academiaId").orEmpty().trim().ifEmpty {
                    if (role == "Administrador") FirebaseMatchManager.DEMO_ACADEMY_ID else ""
                }
                canCreate = role == "Administrador"
                if (resolvedAcademyId.isBlank() && role != "Entrenador") {
                    removeTeamListeners()
                    academyListener?.remove()
                    academyListener = null
                    academyId = ""
                    academyName = ""
                    teams = emptyList()
                    emit(loading = false, error = "Tu usuario todavía no está asociado a una academia.")
                    return@addSnapshotListener
                }
                if (resolvedAcademyId == observedProfileAcademy && role == observedRole && teamsListener != null) {
                    emit()
                    return@addSnapshotListener
                }

                removeTeamListeners()
                academyListener?.remove()
                academyId = resolvedAcademyId
                observedProfileAcademy = resolvedAcademyId
                observedRole = role.orEmpty()
                academyName = "Academia $resolvedAcademyId"
                teams = emptyList()
                emit(loading = true)

                if (role == "Administrador") academyListener = firestore.collection("academias").document(academyId)
                    .addSnapshotListener { academy, academyError ->
                        if (stopped) return@addSnapshotListener
                        if (academyError != null) {
                            emit(error = "No se pudo consultar la academia: ${academyError.localizedMessage ?: "error de Firestore"}")
                        } else if (academy != null && academy.exists()) {
                            academyName = academy.getString("nombre")
                                ?: academy.getString("name")
                                ?: "Academia $academyId"
                            emit()
                        }
                    }

                teamsListener = if (role == "Entrenador") {
                    firestore.collectionGroup("asignacionesEntrenador")
                        .whereEqualTo("entrenadorUid", uid)
                        .addSnapshotListener { snapshot, error ->
                            if (stopped) return@addSnapshotListener
                            if (error != null || snapshot == null) {
                                assignedTeamListeners.forEach(ListenerRegistration::remove)
                                assignedTeamListeners.clear()
                                updateTeams(emptyList())
                                emit(error = "No se pudieron cargar tus asignaciones: ${error?.localizedMessage ?: "respuesta vacía"}")
                                return@addSnapshotListener
                            }
                            assignedTeamListeners.forEach(ListenerRegistration::remove)
                            assignedTeamListeners.clear()
                            val assignments = snapshot.documents.mapNotNull { assignment ->
                                CoachAssignments.parse(assignment.reference.path, uid,
                                    assignment.getString("entrenadorUid"), assignment.getString("estado"))
                            }
                            val resolved = CoachAssignments.resolveAcademy(resolvedAcademyId, assignments)
                            if (resolved == null) {
                                academyId = ""
                                academyName = ""
                                updateTeams(emptyList())
                                emit(error = if (assignments.isEmpty()) {
                                    "No tienes una asignación activa de Entrenador."
                                } else {
                                    "Tu perfil debe indicar cuál de tus academias asignadas quieres consultar."
                                })
                                return@addSnapshotListener
                            }
                            academyId = resolved
                            academyName = "Academia $resolved"
                            val teamIds = assignments.filter { it.academyId == resolved }
                                .map { it.teamId }.distinct()
                            val documents = mutableMapOf<String, DocumentSnapshot>()
                            updateTeams(emptyList())
                            teamIds.forEach { teamId ->
                                val listener = firestore.collection("academias").document(academyId)
                                    .collection("equipos").document(teamId)
                                    .addSnapshotListener { team, teamError ->
                                        if (stopped) return@addSnapshotListener
                                        if (teamError != null) {
                                            emit(error = "No se pudo cargar un equipo asignado: ${teamError.localizedMessage ?: "error de Firestore"}")
                                        } else if (team != null) {
                                            documents[teamId] = team
                                            updateTeams(documents.values.toList())
                                        }
                                    }
                                assignedTeamListeners += listener
                            }
                        }
                } else firestore.collection("academias").document(academyId)
                    .collection("equipos").whereEqualTo("estado", "ACTIVO")
                    .addSnapshotListener { snapshot, teamsError ->
                        if (stopped) return@addSnapshotListener
                        if (teamsError != null) {
                            emit(loading = false, error = "No se pudieron cargar los equipos: ${teamsError.localizedMessage ?: "error de Firestore"}")
                            return@addSnapshotListener
                        }
                        if (snapshot == null) {
                            emit(loading = false, error = "Firestore no devolvió la lista de equipos.")
                            return@addSnapshotListener
                        }

                        updateTeams(snapshot.documents)
                    }
            }

        return {
            stopped = true
            userListener.remove()
            academyListener?.remove()
            removeTeamListeners()
        }
    }

    fun observePlayers(
        team: AcademyTeam,
        onChanged: (List<TeamPlayer>) -> Unit,
        onError: (String) -> Unit
    ): () -> Unit {
        val teamRef = firestore.collection("academias").document(team.academyId)
            .collection("equipos").document(team.id)
        var memberships = emptyList<DocumentSnapshot>()
        var sports = emptyMap<String, DocumentSnapshot>()
        var sportsError: String? = null
        var membershipError: String? = null
        fun emit() {
            val failure = sportsError ?: membershipError
            if (failure != null) {
                onError(failure)
                return
            }
            onChanged(memberships.map { player ->
                val profile = sports[player.id]
                TeamPlayer(
                    id = player.id,
                    name = player.getString("nombreDeportivo") ?: player.getString("nombre")
                        ?: player.getString("name") ?: "Jugador",
                    number = (profile?.getLong("numero") ?: player.getLong("numero") ?: player.getLong("dorsal"))
                        ?.toString() ?: "—",
                    detail = listOfNotNull(profile?.getString("posicion") ?: player.getString("posicion"),
                        player.getString("estado")).joinToString(" · ").ifBlank { "Integrante del equipo" }
                )
            }.sortedBy { it.number.toIntOrNull() ?: Int.MAX_VALUE })
        }
        val sportsListener = teamRef.collection("fichasPlantel").addSnapshotListener { snapshot, error ->
            if (error != null) {
                sportsError = "No se pudieron cargar dorsales y posiciones: ${error.localizedMessage ?: "error de Firestore"}"
                emit()
            } else if (snapshot != null) {
                sportsError = null
                sports = snapshot.documents.associateBy { it.id }
                emit()
            }
        }
        val listener = teamRef
            .collection("membresiasEquipo").whereEqualTo("estado", "ACTIVA")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    membershipError = "No se pudo cargar el plantel: ${error.localizedMessage ?: "error de Firestore"}"
                    emit()
                } else if (snapshot != null) {
                    membershipError = null
                    memberships = snapshot.documents
                    emit()
                }
            }
        return { listener.remove(); sportsListener.remove() }
    }

    suspend fun createTeam(name: String, category: String, division: String, location: String): Result<Unit> = try {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Inicia sesión para registrar un equipo.")
        val user = firestore.collection("usuarios").document(uid).get().await()
        check(user.exists()) { "No se encontró el perfil del usuario." }
        check(user.getString("rol") == "Administrador") {
            "Tu rol no tiene permiso para registrar equipos."
        }
        val access = MatchSchedulingRepository().loadAccess()
        check(access.isAdmin && access.uid == uid) { "Necesitas una asignación activa de Administrador." }
        val academyId = access.academiaId
        val draft = TeamDraft.create(name, category, division, location)
        val collection = firestore.collection("academias").document(academyId).collection("equipos")
        val existing = collection.whereEqualTo("estado", "ACTIVO").get(Source.SERVER).await()
        check(existing.documents.none { doc ->
            TeamDraft.key(
                doc.getString("nombre").orEmpty(),
                doc.getString("categoria").orEmpty(),
                doc.getString("division").orEmpty()
            ) == draft.id
        }) { "Ya existe un equipo activo con ese nombre, categoría y división." }
        val teamRef = collection.document(draft.id)
        firestore.runTransaction { transaction ->
            check(!transaction.get(teamRef).exists()) {
                "Ya existe un equipo con ese nombre, categoría y división."
            }
            transaction.set(teamRef, mapOf(
                "academiaId" to academyId,
                "nombre" to draft.name,
                "categoria" to draft.category,
                "division" to draft.division,
                "ubicacion" to draft.location,
                "estado" to "ACTIVO",
                "entrenadorPrincipalUid" to null,
                "creadoPor" to uid,
                "creadoEn" to FieldValue.serverTimestamp(),
                "editadoPor" to uid,
                "editadoEn" to FieldValue.serverTimestamp()
            ))
        }.await()
        Result.success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }

    data class TeamDraft private constructor(
        val name: String,
        val category: String,
        val division: String,
        val location: String,
        val id: String
    ) {
        companion object {
            private fun canonical(value: String) =
                value.trim().replace(Regex(" +"), " ").lowercase(Locale.ROOT)

            fun key(name: String, category: String, division: String): String =
                listOf(name, category, division).joinToString("|") { canonical(it) }

            fun create(name: String, category: String, division: String, location: String): TeamDraft {
                val fields = listOf(name.trim(), category.trim(), division.trim())
                require(fields[0].length in 1..100) { "Ingresa un nombre de hasta 100 caracteres." }
                require(fields[1].length in 1..100) { "Ingresa una categoría de hasta 100 caracteres." }
                require(fields[2].length <= 100) { "La división no puede superar 100 caracteres." }
                require(fields.all { field -> field.none { it == '/' || it == '|' || it.isISOControl() } }) {
                    "El nombre, categoría y división no pueden incluir / ni |."
                }
                val normalizedLocation = location.trim()
                require(normalizedLocation.length <= 200) { "La ubicación no puede superar 200 caracteres." }
                return TeamDraft(fields[0], fields[1], fields[2], normalizedLocation, key(fields[0], fields[1], fields[2]))
            }
        }
    }
}
