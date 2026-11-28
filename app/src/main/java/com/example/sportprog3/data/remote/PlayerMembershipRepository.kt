package com.example.sportprog3.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

data class PlayerTeamStatus(val teamName: String, val category: String, val state: String)
data class PlayerMembershipState(
    val teams: List<PlayerTeamStatus> = emptyList(),
    val requests: List<PlayerTeamStatus> = emptyList()
)

class PlayerMembershipRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    suspend fun load(): PlayerMembershipState {
        val uid = auth.currentUser?.uid ?: error("Inicia sesión para consultar tu equipo.")
        val memberships = db.collectionGroup("membresiasEquipo").whereEqualTo("jugadorUid", uid)
            .get(Source.SERVER).await().documents.filter { it.getString("estado") == "ACTIVA" }
        val requests = db.collectionGroup("solicitudesDemo").whereEqualTo("jugadorUid", uid)
            .get(Source.SERVER).await().documents
        val teamRefs = (memberships + requests).map { document ->
            val parent = requireNotNull(document.reference.parent.parent) { "La membresía no tiene equipo." }
            check(parent.parent.id == "equipos" && parent.path.split("/").size == 4) {
                "La membresía tiene una ubicación inválida."
            }
            parent
        }.distinctBy { it.path }
        val teams = teamRefs.associate { ref ->
            val team = ref.get(Source.SERVER).await()
            check(team.exists()) { "No se encontró un equipo asociado a tu perfil." }
            ref.path to (requireNotNull(team.getString("nombre")) { "El equipo no tiene nombre." } to
                listOfNotNull(team.getString("categoria"), team.getString("division"))
                    .filter { it.isNotBlank() }.joinToString(" · "))
        }
        fun status(path: String, state: String): PlayerTeamStatus {
            val (name, category) = requireNotNull(teams[path]) { "No se encontró el equipo." }
            return PlayerTeamStatus(name, category, state)
        }
        check(auth.currentUser?.uid == uid) { "La sesión cambió durante la consulta." }
        return PlayerMembershipState(
            memberships.map { status(requireNotNull(it.reference.parent.parent).path, "ACTIVA") },
            requests.map { status(requireNotNull(it.reference.parent.parent).path,
                requireNotNull(it.getString("estado")) { "La solicitud no tiene estado." }) }
        )
    }
}
