package com.example.sportprog3.data.remote

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class DirectoryCoach(val uid: String, val name: String, val eligible: Boolean)

class CoachManagementRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    suspend fun loadDirectory(academyId: String): List<DirectoryCoach> {
        val targetAcademy = academyId.ifBlank { FirebaseMatchManager.DEMO_ACADEMY_ID }
        val academy = db.collection("academias").document(targetAcademy)
        val entries = academy.collection("directorioEntrenadores").get(Source.SERVER).await()
        return entries.documents.map { entry ->
            val name = listOf(entry.getString("nombre"), entry.getString("apellidos"))
                .filterNotNull().joinToString(" ").trim()
            check(name.isNotEmpty()) { "Hay un entrenador sin nombre válido en el directorio." }
            val member = academy.collection("miembros").document(entry.id).get(Source.SERVER).await()
            DirectoryCoach(entry.id, name, member.getBoolean("activo") == true &&
                member.getString("estadoRol") == "APROBADO" && member.getString("rol") == "Entrenador")
        }.sortedWith(compareBy<DirectoryCoach, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.uid })
    }

    fun observePendingCoaches(
        academyId: String,
        onChanged: (List<DirectoryCoach>) -> Unit,
        onError: (String) -> Unit
    ): () -> Unit {
        val targetAcademy = academyId.ifBlank { FirebaseMatchManager.DEMO_ACADEMY_ID }

        val userListener = db.collection("usuarios")
            .whereEqualTo("rol", "Entrenador")
            .addSnapshotListener { usersSnapshot, usersError ->
                if (usersError != null) {
                    onError(usersError.localizedMessage ?: "Error consultando usuarios.")
                    return@addSnapshotListener
                }
                if (usersSnapshot == null) return@addSnapshotListener

                val academyRef = db.collection("academias").document(targetAcademy)
                academyRef.collection("miembros").get(Source.SERVER).addOnSuccessListener { membersSnapshot ->
                    val pendingList = mutableListOf<DirectoryCoach>()
                    val memberMap = membersSnapshot.documents.associateBy { it.id }

                    for (userDoc in usersSnapshot.documents) {
                        val uid = userDoc.id
                        val memberDoc = memberMap[uid]
                        val isApproved = memberDoc != null &&
                            memberDoc.getBoolean("activo") == true &&
                            memberDoc.getString("estadoRol") == "APROBADO"

                        if (!isApproved) {
                            val name = listOf(userDoc.getString("nombre"), userDoc.getString("apellidos"))
                                .filterNotNull().joinToString(" ").trim()
                                .ifBlank { userDoc.getString("email") ?: "Entrenador (${uid.take(8)})" }
                            pendingList.add(DirectoryCoach(uid, name, false))
                        }
                    }

                    onChanged(pendingList.sortedBy { it.name.lowercase() })
                }.addOnFailureListener { err ->
                    onError(err.localizedMessage ?: "Error consultando miembros.")
                }
            }

        return { userListener.remove() }
    }

    suspend fun approveCoach(academyId: String, coachUid: String) {
        val targetAcademy = academyId.ifBlank { FirebaseMatchManager.DEMO_ACADEMY_ID }
        val userRef = db.collection("usuarios").document(coachUid)
        val miembroRef = db.collection("academias").document(targetAcademy).collection("miembros").document(coachUid)
        val accesoRef = db.collection("accesos").document(coachUid)

        val user = userRef.get(Source.SERVER).await()
        val nombre = user.getString("nombre").orEmpty().ifBlank { "Entrenador" }
        val apellidos = user.getString("apellidos").orEmpty()
        val directorioRef = db.collection("academias").document(targetAcademy)
            .collection("directorioEntrenadores").document(coachUid)

        db.runTransaction { tx ->
            tx.set(miembroRef, mapOf(
                "rol" to "Entrenador",
                "estadoRol" to "APROBADO",
                "activo" to true,
                "equipoIds" to listOf("los-cedros")
            ), SetOptions.merge())

            tx.set(userRef, mapOf(
                "rol" to "Entrenador",
                "estadoRol" to "aprobado",
                "academiaId" to targetAcademy
            ), SetOptions.merge())

            tx.set(accesoRef, mapOf(
                "estadoCuenta" to "ACTIVA"
            ), SetOptions.merge())

            tx.set(directorioRef, mapOf(
                "nombre" to nombre,
                "apellidos" to apellidos
            ), SetOptions.merge())
        }.await()
    }

    suspend fun changePrincipal(team: AcademyTeam, coachUid: String, activate: Boolean) {
        require(coachUid.matches(Regex("[A-Za-z0-9_-]{1,128}"))) { "El entrenador seleccionado no es válido." }
        val actor = auth.currentUser?.uid ?: error("Inicia sesión para gestionar entrenadores.")
        val academyRef = db.collection("academias").document(team.academyId)
        val teamRef = academyRef.collection("equipos").document(team.id)
        val memberRef = academyRef.collection("miembros").document(coachUid)
        val assignment = teamRef.collection("asignacionesEntrenador").document(coachUid)
        val dirRef = academyRef.collection("directorioEntrenadores").document(coachUid)
        val userRef = db.collection("usuarios").document(coachUid)
        val event = assignment.collection("historial").document(UUID.randomUUID().toString())

        db.runTransaction { tx ->
            // ALL READS MUST BE EXECUTED BEFORE ALL WRITES
            val currentTeam = tx.get(teamRef)
            val currentAssignment = tx.get(assignment)
            val member = if (activate) tx.get(memberRef) else null
            val dirDoc = if (activate) tx.get(dirRef) else null
            val uDoc = if (activate) tx.get(userRef) else null

            // Validations
            check(currentTeam.getString("estado") == "ACTIVO") { "El equipo ya no está activo." }
            check(currentTeam.contains("entrenadorPrincipalUid")) {
                "Este equipo necesita una migración antes de gestionar su entrenador principal."
            }
            val principal = currentTeam.getString("entrenadorPrincipalUid")
            if (activate) {
                check(principal == null) { "Finaliza primero la asignación del entrenador principal actual." }
                check(member?.getBoolean("activo") == true && member.getString("rol") == "Entrenador" &&
                    member.getString("estadoRol") == "APROBADO") {
                    "El usuario debe ser un entrenador aprobado y activo en esta academia."
                }
                check(!currentAssignment.exists() || currentAssignment.getString("estado") == "INACTIVA") {
                    "La asignación existente requiere revisión antes de continuar."
                }
            } else {
                check(principal == coachUid && currentAssignment.getString("estado") == "ACTIVA") {
                    "La asignación cambió. Actualiza el equipo e inténtalo de nuevo."
                }
            }
            if (currentAssignment.exists()) {
                check(currentAssignment.contains("historialId")) {
                    "Esta asignación anterior necesita una migración para conservar su historial."
                }
            }

            var coachName = "Entrenador Principal"
            if (activate) {
                val dirName = if (dirDoc != null && dirDoc.exists()) listOfNotNull(dirDoc.getString("nombre"), dirDoc.getString("apellidos")).joinToString(" ").trim() else ""
                val uName = if (uDoc != null && uDoc.exists()) listOfNotNull(uDoc.getString("nombre"), uDoc.getString("apellidos")).joinToString(" ").trim() else ""
                coachName = dirName.ifBlank { uName.ifBlank { "Entrenador Principal" } }
            }

            // ALL WRITES EXECUTE AFTER ALL READS
            val now = FieldValue.serverTimestamp()
            val state = if (activate) "ACTIVA" else "INACTIVA"
            val changes = mutableMapOf<String, Any?>(
                "entrenadorUid" to coachUid, "estado" to state, "principal" to true,
                "hasta" to if (activate) null else now, "historialId" to event.id,
                "editadoPor" to actor, "editadoEn" to now
            )
            if (activate) changes["desde"] = now

            if (currentAssignment.exists()) {
                tx.update(assignment, changes)
            } else {
                changes["creadoPor"] = actor
                changes["creadoEn"] = now
                tx.set(assignment, changes)
            }

            tx.update(teamRef, mapOf(
                "entrenadorPrincipalUid" to if (activate) coachUid else null,
                "entrenadorPrincipalNombre" to if (activate) coachName else "Sin DT asignado",
                "editadoPor" to actor,
                "editadoEn" to now
            ))

            tx.set(event, mapOf(
                "entrenadorUid" to coachUid,
                "estado" to state,
                "creadoPor" to actor,
                "creadoEn" to now
            ))
        }.await()
    }
}
