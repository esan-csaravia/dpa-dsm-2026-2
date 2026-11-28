package com.example.sportprog3.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

object PlayerPositions {
    val values = listOf("Portero", "Defensa", "Mediocampo", "Delantero")

    fun normalize(value: String?): String? = when (value?.trim()?.lowercase()) {
        "portero", "arquero" -> "Portero"
        "defensa", "defensor" -> "Defensa"
        "mediocampo", "mediocampista", "volante" -> "Mediocampo"
        "delantero" -> "Delantero"
        else -> null
    }
}

data class RosterSports(val number: Int, val position: String)

class RosterSportsRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    suspend fun ensureDefaults(team: DocumentReference): Map<String, RosterSports> {
        val members = team.collection("membresiasEquipo").whereEqualTo("estado", "ACTIVA")
            .get(Source.SERVER).await().documents
        val profiles = team.collection("fichasPlantel").get(Source.SERVER).await().documents.associateBy { it.id }
        val reserved = team.collection("dorsalesPlantel").get(Source.SERVER).await().documents
            .map { it.id.toInt() }.toMutableSet()
        val legacyNumbers = members.mapNotNull { (it.getLong("dorsal") ?: it.getLong("numero"))?.toInt() }
            .filter { it in 1..99 }.toSet()
        val actor = auth.currentUser?.uid ?: error("Inicia sesión para preparar el plantel.")
        members.filter { it.id !in profiles }.forEach { member ->
            val existingNumber = (member.getLong("dorsal") ?: member.getLong("numero"))?.toInt()
            val options = (1..99).filter { it !in reserved && it !in legacyNumbers }.shuffled()
            val number = existingNumber?.takeIf { it in 1..99 && it !in reserved }
                ?: options.firstOrNull() ?: error("No quedan dorsales disponibles en este equipo.")
            val profileRef = team.collection("fichasPlantel").document(member.id)
            val reservation = team.collection("dorsalesPlantel").document(number.toString())
            val position = PlayerPositions.normalize(member.getString("posicion")) ?: "Mediocampo"
            db.runTransaction { tx ->
                val current = tx.get(profileRef)
                val currentMember = tx.get(member.reference)
                val currentReservation = tx.get(reservation)
                check(currentMember.getString("estado") == "ACTIVA") { "El plantel cambió. Vuelve a cargarlo." }
                if (!current.exists()) {
                    check(!currentReservation.exists()) { "El dorsal acaba de asignarse. Vuelve a cargar el plantel." }
                    val now = FieldValue.serverTimestamp()
                    tx.set(profileRef, mapOf("numero" to number, "posicion" to position,
                        "creadoPor" to actor, "creadoEn" to now, "editadoPor" to actor, "editadoEn" to now))
                    tx.set(reservation, mapOf("membresiaId" to member.id, "creadoEn" to now))
                }
            }.await()
            reserved += number
        }
        return team.collection("fichasPlantel").get(Source.SERVER).await().documents.associate {
            it.id to RosterSports(requireNotNull(it.getLong("numero")).toInt(),
                requireNotNull(it.getString("posicion")))
        }
    }

    suspend fun savePosition(academyId: String, teamId: String, membershipId: String, position: String) {
        require(position in PlayerPositions.values) { "Selecciona una posición válida." }
        val actor = auth.currentUser?.uid ?: error("Inicia sesión para editar el plantel.")
        db.collection("academias").document(academyId).collection("equipos").document(teamId)
            .collection("fichasPlantel").document(membershipId).update(mapOf(
                "posicion" to position, "editadoPor" to actor, "editadoEn" to FieldValue.serverTimestamp()
            )).await()
    }
}
