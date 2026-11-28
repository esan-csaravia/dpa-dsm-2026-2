package com.example.sportprog3.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

data class DemoCandidate(val uid: String, val name: String, val assignedTeam: String? = null)
data class DemoRequest(val uid: String, val name: String, val state: String)
data class DemoRecruitmentState(val candidates: List<DemoCandidate>, val requests: List<DemoRequest>)

class DemoRecruitmentRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private fun academy(team: AcademyTeam) = db.collection("academias").document(team.academyId)
    private fun team(team: AcademyTeam) = academy(team).collection("equipos").document(team.id)

    suspend fun load(team: AcademyTeam): DemoRecruitmentState {
        val candidateMap = mutableMapOf<String, String>()

        // 1. Load registered players from `usuarios` collection
        try {
            val userDocs = db.collection("usuarios")
                .whereEqualTo("rol", "Jugador")
                .get().await().documents
            for (doc in userDocs) {
                val pDoc = db.collection("perfilesJugadores").document(doc.id).get().await()
                val name = pDoc.getString("nombreDeportivo")
                    ?: listOfNotNull(doc.getString("nombre"), doc.getString("apellidos")).joinToString(" ").trim()
                    .ifBlank { doc.getString("email") ?: "Jugador (${doc.id.take(8)})" }
                if (name.isNotBlank()) {
                    candidateMap[doc.id] = name
                }
            }
        } catch (_: Exception) {}

        // 2. Load candidates from `directorioJugadoresDemo`
        try {
            val docs = academy(team).collection("directorioJugadoresDemo").get().await().documents
            for (doc in docs) {
                val name = doc.getString("nombreDeportivo") ?: doc.getString("nombre") ?: ""
                if (name.isNotBlank() && !candidateMap.containsKey(doc.id)) {
                    candidateMap[doc.id] = name
                }
            }
        } catch (_: Exception) {}

        // 3. Query all active memberships across all teams of this academy
        val academyAssignedMap = mutableMapOf<String, String>()
        try {
            val teamDocs = academy(team).collection("equipos").get().await().documents
            for (tDoc in teamDocs) {
                val tName = tDoc.getString("nombre") ?: tDoc.id
                val mDocs = tDoc.reference.collection("membresiasEquipo").get().await().documents
                for (mDoc in mDocs) {
                    if (mDoc.getString("estado") == "ACTIVA") {
                        academyAssignedMap[mDoc.id] = tName
                    }
                }
            }
        } catch (_: Exception) {}

        val currentTeamName = team.name

        // Exclude players who belong to the current team.
        // For players belonging to ANOTHER team, mark their assignedTeam.
        val candidates = candidateMap
            .filterNot { (uid, _) -> academyAssignedMap[uid] == currentTeamName }
            .map { (uid, name) ->
                val otherTeam = academyAssignedMap[uid]
                DemoCandidate(uid, name, assignedTeam = otherTeam)
            }
            .sortedBy { it.name.lowercase() }

        val requests = try {
            team(team).collection("solicitudesDemo").get().await()
                .documents.map {
                    DemoRequest(it.id, it.getString("nombreDeportivo") ?: "Jugador",
                        it.getString("estado") ?: "SOLICITADA")
                }.sortedBy { it.name }
        } catch (_: Exception) {
            emptyList()
        }

        return DemoRecruitmentState(candidates, requests)
    }

    suspend fun request(team: AcademyTeam, candidate: DemoCandidate) {
        check(candidate.assignedTeam == null) {
            "El jugador ya está asignado al equipo '${candidate.assignedTeam}'. Debes desvincularlo antes."
        }
        val uid = auth.currentUser?.uid ?: error("Inicia sesión para solicitar incorporaciones.")
        team(team).collection("solicitudesDemo").document(candidate.uid).set(mapOf(
            "jugadorUid" to candidate.uid, "nombreDeportivo" to candidate.name,
            "estado" to "SOLICITADA", "solicitadoPor" to uid,
            "solicitadoEn" to FieldValue.serverTimestamp(),
            "resueltoPor" to null, "resueltoEn" to null
        )).await()
    }

    suspend fun incorporateDirectly(team: AcademyTeam, candidate: DemoCandidate) {
        check(candidate.assignedTeam == null) {
            "El jugador ya está asignado al equipo '${candidate.assignedTeam}'. Debes desvincularlo de su equipo actual antes de asignarlo."
        }
        val uid = auth.currentUser?.uid ?: error("Inicia sesión para incorporar jugadores.")
        val teamRef = team(team)
        val membership = teamRef.collection("membresiasEquipo").document(candidate.uid)
        val reservation = academy(team).collection("reservasJugadorDemo").document(candidate.uid)
        val now = FieldValue.serverTimestamp()

        db.runTransaction { tx ->
            tx.set(reservation, mapOf("equipoId" to team.id, "creadoEn" to now), SetOptions.merge())
            tx.set(membership, mapOf(
                "jugadorUid" to candidate.uid,
                "jugadorId" to candidate.uid,
                "nombreDeportivo" to candidate.name,
                "estado" to "ACTIVA",
                "desde" to now,
                "hasta" to null,
                "creadoPor" to uid,
                "creadoEn" to now
            ), SetOptions.merge())
        }.await()
    }

    suspend fun unlinkPlayer(team: AcademyTeam, playerUid: String) {
        val uid = auth.currentUser?.uid ?: error("Inicia sesión para desvincular jugadores.")
        val teamRef = team(team)
        val membershipRef = teamRef.collection("membresiasEquipo").document(playerUid)
        val reservationRef = academy(team).collection("reservasJugadorDemo").document(playerUid)
        val now = FieldValue.serverTimestamp()

        db.runTransaction { tx ->
            tx.update(membershipRef, mapOf(
                "estado" to "DESVINCULADO",
                "hasta" to now,
                "editadoPor" to uid,
                "editadoEn" to now
            ))
            if (tx.get(reservationRef).exists()) {
                tx.delete(reservationRef)
            }
        }.await()
    }

    suspend fun resolve(team: AcademyTeam, request: DemoRequest, approve: Boolean) {
        val uid = auth.currentUser?.uid ?: error("Inicia sesión para revisar incorporaciones.")
        val teamRef = team(team)
        val requestRef = teamRef.collection("solicitudesDemo").document(request.uid)
        val membership = teamRef.collection("membresiasEquipo").document(request.uid)
        val reservation = academy(team).collection("reservasJugadorDemo").document(request.uid)
        db.runTransaction { tx ->
            val current = tx.get(requestRef)
            check(current.getString("estado") == "SOLICITADA" &&
                current.getString("nombreDeportivo") == request.name) {
                "La solicitud cambió. Actualiza la lista."
            }
            val now = FieldValue.serverTimestamp()
            tx.update(requestRef, mapOf("estado" to if (approve) "APROBADA" else "RECHAZADA",
                "resueltoPor" to uid, "resueltoEn" to now))
            if (approve) {
                tx.set(reservation, mapOf("equipoId" to team.id, "creadoEn" to now), SetOptions.merge())
                tx.set(membership, mapOf("jugadorUid" to request.uid, "jugadorId" to request.uid,
                    "nombreDeportivo" to request.name, "estado" to "ACTIVA", "desde" to now,
                    "hasta" to null, "creadoPor" to uid, "creadoEn" to now), SetOptions.merge())
            }
        }.await()
    }
}
