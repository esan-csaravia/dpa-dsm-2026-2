package com.example.sportprog3.data.remote

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Date
import java.util.UUID
import kotlinx.coroutines.tasks.await

data class SchedulingAccess(
    val uid: String,
    val academiaId: String,
    val isAdmin: Boolean,
    val equipoIds: List<String>,
    val demoFallback: Boolean
)

data class SchedulingTeam(val id: String, val nombre: String)

object SchedulingTeamSelection {
    fun initial(academyId: String, teams: List<SchedulingTeam>, preferred: AcademyTeam?): String? =
        if (preferred == null) teams.firstOrNull()?.id
        else teams.firstOrNull { preferred.academyId == academyId && it.id == preferred.id }?.id
}

data class ScheduledMatch(
    val id: String,
    val rivalId: String,
    val rivalNombre: String,
    val condicion: String,
    val fechaMillis: Long,
    val canchaId: String,
    val ubicacion: String,
    val estado: String,
    val fase: String
) {
    fun isPendingStart(): Boolean =
        estado == "PROGRAMADO" && fase == "SIN_INICIAR" ||
            estado == "EN_VIVO" && fase == "SIN_INICIAR"

    fun isInProgress(): Boolean =
        estado in listOf("PRIMER_TIEMPO", "ENTRETIEMPO", "SEGUNDO_TIEMPO", "EN_VIVO") &&
            fase in listOf("PRIMER_TIEMPO", "ENTRETIEMPO", "SEGUNDO_TIEMPO", "EN_CURSO", "PAUSADO")
}

data class MatchScheduleDraft(
    val rivalId: String,
    val rivalNombre: String,
    val condicion: String,
    val fechaMillis: Long,
    val canchaId: String,
    val ubicacion: String
)

data class LineupCandidate(
    val jugadorId: String,
    val nombre: String,
    val numero: String,
    val posicion: String,
    val selected: Boolean = false,
    val titular: Boolean = true,
    val membershipId: String = jugadorId,
    val jugadorUid: String? = null
)

data class LineupPreparation(
    val players: List<LineupCandidate>,
    val unavailablePlayerIds: List<String>,
    val previousExecution: Boolean
)

object LineupPreparationPolicy {
    fun restore(
        players: List<LineupCandidate>,
        savedIds: List<String>,
        substituteIds: List<String>,
        savedExecution: String?,
        matchExecution: String
    ): LineupPreparation {
        val sameExecution = savedExecution == matchExecution
        val saved = if (sameExecution) savedIds.toSet() else emptySet()
        val substitutes = substituteIds.toSet()
        return LineupPreparation(
            players = players.map {
                it.copy(selected = it.jugadorId in saved, titular = it.jugadorId !in substitutes)
            },
            unavailablePlayerIds = savedIds.filter { id -> sameExecution && players.none { it.jugadorId == id } },
            previousExecution = savedIds.isNotEmpty() && !sameExecution
        )
    }

    fun canStart(confirmed: Boolean, lineupExecution: String?, matchExecution: String): Boolean =
        confirmed && lineupExecution == matchExecution

    fun eligibleIds(
        confirmed: Boolean, lineupExecution: String?, matchExecution: String?, playerIds: List<String>
    ): Set<String> =
        if (matchExecution != null && canStart(confirmed, lineupExecution, matchExecution)) {
            playerIds.toSet()
        } else emptySet()
}

object MatchScheduleValidation {
    const val SLOT_MS = 1_800_000L
    const val DURATION_MINUTES = 120L

    fun parseDateTime(date: String, time: String, zone: ZoneId = ZoneId.systemDefault()): Long {
        require(Regex("\\d{4}-\\d{2}-\\d{2}").matches(date) &&
            Regex("\\d{2}:\\d{2}").matches(time)) { "Usa fecha yyyy-MM-dd y hora HH:mm." }
        val local = LocalDateTime.parse(
            "$date $time",
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT)
        )
        val offsets = zone.rules.getValidOffsets(local)
        require(offsets.size == 1) { "La hora no existe o es ambigua en esta zona horaria." }
        return local.toInstant(offsets.single()).toEpochMilli()
    }

    fun validate(draft: MatchScheduleDraft, nowMillis: Long = System.currentTimeMillis()) {
        require(draft.rivalNombre.trim().length in 1..100) { "Ingresa el nombre del rival (máximo 100 caracteres)." }
        require(Regex("externo-[a-zA-Z0-9_-]{1,128}").matches(draft.rivalId)) { "ID de rival inválido." }
        require(draft.condicion in listOf("LOCAL", "VISITANTE")) { "Condición inválida." }
        require(draft.fechaMillis > nowMillis) { "La fecha y hora deben ser futuras." }
        require(draft.fechaMillis % SLOT_MS == 0L) { "Selecciona un horario cada 30 minutos (:00 o :30)." }
        require(Regex("[a-z0-9-]{1,60}").matches(draft.canchaId)) {
            "La cancha debe usar un ID compartido de 1–60 letras ASCII minúsculas, números o guiones."
        }
        require(draft.ubicacion.trim().length in 1..200) { "Ingresa la ubicación (máximo 200 caracteres)." }
    }

    fun reservationIds(equipoId: String, canchaId: String, slotInicio: Long): List<String> =
        (0L..3L).flatMap { offset ->
            listOf("equipo_${equipoId}_${slotInicio + offset}", "cancha_${canchaId}_${slotInicio + offset}")
        }

    fun requireSameExternalRival(oldRivalId: String?, newRivalId: String) {
        require(oldRivalId != null && oldRivalId.startsWith("externo-") && oldRivalId == newRivalId) {
            "Este partido tiene un rival interno o heredado que no se puede editar desde esta pantalla."
        }
    }

    fun validateLineup(players: List<LineupCandidate>) {
        require(players.isNotEmpty() && players.size <= 16) { "Selecciona entre 1 y 16 jugadores reales." }
        require(players.count { it.titular } in 1..11) { "Selecciona entre 1 y 11 titulares." }
        require(players.map { it.jugadorId }.distinct().size == players.size) { "Hay jugadores duplicados." }
        require(players.all { it.nombre.trim().length in 1..100 && it.posicion.trim().length in 1..100 &&
            it.numero.toIntOrNull() in 1..99 }) { "Completa nombre, posición y dorsal (1–99) de cada jugador." }
        require(players.all { it.posicion in PlayerPositions.values }) { "Selecciona una de las cuatro posiciones del plantel." }
        require(players.map { it.numero.toInt() }.distinct().size == players.size) { "No repitas dorsales." }
    }
}

class MatchSchedulingRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private fun academy(id: String) = db.collection("academias").document(id)
    private fun team(a: String, e: String) = academy(a).collection("equipos").document(e)
    private fun requireId(id: String) {
        require(id.isNotBlank() && '/' !in id) { "Identificador inválido." }
    }

    private fun accessFrom(
        uid: String, academiaId: String, account: DocumentSnapshot, member: DocumentSnapshot,
        fallback: Boolean
    ): SchedulingAccess {
        check(account.getString("estadoCuenta") == "ACTIVA") { "La cuenta no está activa." }
        check(member.getBoolean("activo") == true && member.getString("estadoRol") == "APROBADO") {
            "Se necesita un Administrador activo y aprobado en esta academia."
        }
        val role = member.getString("rol")
        check(role in listOf("Administrador", "Entrenador")) { "Acceso solo para administrador o entrenador." }
        return SchedulingAccess(uid, academiaId, role == "Administrador",
            (member.get("equipoIds") as? List<*>)?.filterIsInstance<String>().orEmpty(), fallback)
    }

    suspend fun loadAccess(): SchedulingAccess {
        val uid = auth.currentUser?.uid ?: error("Inicia sesión para consultar partidos.")
        val profile = db.collection("usuarios").document(uid).get(Source.SERVER).await()
        check(profile.exists()) { "No se encontró el perfil del usuario." }
        val profileAcademy = profile.getString("academiaId").orEmpty().trim()
        val account = db.collection("accesos").document(uid).get(Source.SERVER).await()
        check(account.getString("estadoCuenta") == "ACTIVA") { "La cuenta no está activa." }
        val memberAcademyId = profileAcademy.ifEmpty { "academia-demo" }
        val member = if (profile.getString("rol") == "Administrador") {
            academy(memberAcademyId).collection("miembros").document(uid).get(Source.SERVER).await()
        } else null
        if (member?.getString("rol") == "Administrador") {
            return accessFrom(uid, memberAcademyId, account, member, profileAcademy.isEmpty())
        }

        check(profile.getString("rol") == "Entrenador") {
            "Acceso solo para administrador o entrenador."
        }
        val assignments = db.collectionGroup("asignacionesEntrenador")
            .whereEqualTo("entrenadorUid", uid)
            .get(Source.SERVER).await().documents.mapNotNull { assignment ->
                CoachAssignments.parse(assignment.reference.path, uid,
                    assignment.getString("entrenadorUid"), assignment.getString("estado"))
            }
        val academyId = CoachAssignments.resolveAcademy(profileAcademy, assignments)
            ?: error(if (assignments.isEmpty()) "No tienes una asignación activa de Entrenador."
                else "Tu perfil debe indicar cuál de tus academias asignadas quieres consultar.")
        requireId(academyId)
        val teamIds = assignments.filter { it.academyId == academyId }.map { it.teamId }.distinct()
        check(teamIds.isNotEmpty()) { "No tienes una asignación activa de Entrenador en esta academia." }
        return SchedulingAccess(uid, academyId, false, teamIds, profileAcademy.isEmpty())
    }

    private suspend fun refreshAccess(access: SchedulingAccess): SchedulingAccess {
        val fresh = loadAccess()
        check(fresh.uid == access.uid && fresh.academiaId == access.academiaId) { "La sesión cambió. Recarga." }
        return fresh
    }

    private suspend fun checkTeam(access: SchedulingAccess, equipoId: String): DocumentSnapshot {
        requireId(equipoId)
        if (!access.isAdmin) {
            check(equipoId in access.equipoIds) { "Equipo no autorizado." }
            val assignment = team(access.academiaId, equipoId).collection("asignacionesEntrenador")
                .document(access.uid).get(Source.SERVER).await()
            check(assignment.getString("estado") == "ACTIVA" &&
                assignment.getString("entrenadorUid") == access.uid) {
                "No tienes asignación activa a este equipo."
            }
        }
        val doc = team(access.academiaId, equipoId).get(Source.SERVER).await()
        check(doc.getString("estado") == "ACTIVO") { "El equipo no está activo." }
        return doc
    }

    suspend fun loadTeams(access: SchedulingAccess): List<SchedulingTeam> {
        val fresh = refreshAccess(access)
        val docs = if (fresh.isAdmin) {
            academy(fresh.academiaId).collection("equipos").whereEqualTo("estado", "ACTIVO")
                .get(Source.SERVER).await().documents
        } else {
            fresh.equipoIds.distinct().mapNotNull { id ->
                requireId(id)
                val assignment = team(fresh.academiaId, id).collection("asignacionesEntrenador")
                    .document(fresh.uid).get(Source.SERVER).await()
                if (assignment.getString("estado") != "ACTIVA" ||
                    assignment.getString("entrenadorUid") != fresh.uid
                ) null
                else team(fresh.academiaId, id).get(Source.SERVER).await()
                    .takeIf { it.getString("estado") == "ACTIVO" }
            }
        }
        return docs.map { SchedulingTeam(it.id, it.getString("nombre") ?: it.id) }.sortedBy { it.nombre }
    }

    suspend fun loadMatches(access: SchedulingAccess, equipoId: String): List<ScheduledMatch> {
        val fresh = refreshAccess(access)
        checkTeam(fresh, equipoId)
        return team(fresh.academiaId, equipoId).collection("partidos").get(Source.SERVER).await()
            .documents.map { doc ->
                val local = doc.getString("equipoLocalId") == equipoId
                val estado = doc.getString("estado").orEmpty()
                ScheduledMatch(doc.id,
                    doc.getString(if (local) "equipoVisitanteId" else "equipoLocalId").orEmpty(),
                    doc.getString(if (local) "equipoVisitanteNombre" else "equipoLocalNombre").orEmpty(),
                    if (local) "LOCAL" else "VISITANTE",
                    doc.getTimestamp("fecha")?.toDate()?.time ?: 0L,
                    doc.getString("canchaId").orEmpty(), doc.getString("ubicacion").orEmpty(),
                    estado, doc.getString("fase") ?: if (estado == "PROGRAMADO") "SIN_INICIAR" else "")
            }.sortedBy { it.fechaMillis }
    }

    fun newRivalId(): String = "externo-${UUID.randomUUID()}"

    suspend fun loadPreparation(access: SchedulingAccess, equipoId: String, partidoId: String): LineupPreparation {
        val fresh = refreshAccess(access)
        checkTeam(fresh, equipoId)
        requireId(partidoId)
        val teamRef = team(fresh.academiaId, equipoId)
        val matchRef = teamRef.collection("partidos").document(partidoId)
        val match = matchRef.get(Source.SERVER).await()
        requireEditable(match)
        val lineup = matchRef.collection("alineaciones").document("inicial").get(Source.SERVER).await()
        val sports = RosterSportsRepository(db, auth).ensureDefaults(teamRef)
        val candidates = teamRef.collection("membresiasEquipo").whereEqualTo("estado", "ACTIVA")
            .get(Source.SERVER).await().documents.map { member ->
                val playerId = member.getString("jugadorId") ?: member.getString("jugadorUid") ?: member.id
                val profile = requireNotNull(sports[member.id]) { "Falta la ficha deportiva de un jugador." }
                LineupCandidate(playerId,
                    member.getString("nombreDeportivo")
                        ?: member.getString("nombre").orEmpty(),
                    profile.number.toString(), profile.position,
                    membershipId = member.id, jugadorUid = member.getString("jugadorUid"))
            }.distinctBy { it.jugadorId }
        val ids = (lineup.get("jugadorIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
        val substitutes = (lineup.get("suplentes") as? List<*>)?.filterIsInstance<String>().orEmpty()
        return LineupPreparationPolicy.restore(
            candidates, ids, substitutes, lineup.getString("ejecucionId"),
            match.getString("ejecucionId") ?: "inicial"
        )
    }

    suspend fun confirmInitialLineup(
        access: SchedulingAccess, equipoId: String, partidoId: String, players: List<LineupCandidate>
    ) {
        MatchScheduleValidation.validateLineup(players)
        val fresh = refreshAccess(access)
        checkTeam(fresh, equipoId)
        requireId(partidoId)
        players.forEach { requireId(it.jugadorId); requireId(it.membershipId) }
        val teamRef = team(fresh.academiaId, equipoId)
        val matchRef = teamRef.collection("partidos").document(partidoId)
        val lineupRef = matchRef.collection("alineaciones").document("inicial")
        db.runTransaction { tx ->
            val account = tx.get(db.collection("accesos").document(fresh.uid))
            check(auth.currentUser?.uid == fresh.uid) { "La sesión cambió." }
            if (fresh.isAdmin) {
                val member = tx.get(academy(fresh.academiaId).collection("miembros").document(fresh.uid))
                check(accessFrom(fresh.uid, fresh.academiaId, account, member, fresh.demoFallback).isAdmin)
            } else {
                val profile = tx.get(db.collection("usuarios").document(fresh.uid))
                check(account.getString("estadoCuenta") == "ACTIVA" &&
                    profile.getString("rol") == "Entrenador") {
                    "Se necesita una cuenta activa y un rol Entrenador."
                }
                val profileAcademy = profile.getString("academiaId").orEmpty().trim()
                check(profileAcademy.isEmpty() || profileAcademy == fresh.academiaId) {
                    "Tu perfil pertenece a otra academia."
                }
                val assignment = tx.get(teamRef.collection("asignacionesEntrenador").document(fresh.uid))
                check(assignment.getString("estado") == "ACTIVA" &&
                    assignment.getString("entrenadorUid") == fresh.uid) {
                    "No tienes asignación activa a este equipo."
                }
            }
            if (!fresh.isAdmin) {
                check(equipoId in fresh.equipoIds)
            }
            check(tx.get(teamRef).getString("estado") == "ACTIVO")
            val match = tx.get(matchRef)
            requireEditable(match)
            val oldLineup = tx.get(lineupRef)
            val existingPlayers = players.associate { player ->
                player.jugadorId to tx.get(matchRef.collection("jugadores").document(player.jugadorId))
            }
            existingPlayers.values.filter { it.exists() }.forEach { snapshot ->
                check(snapshot.contains("creadoPor") == snapshot.contains("creadoEn")) {
                    "Un jugador tiene auditoría de creación incompleta. Corrige el registro antes de confirmar."
                }
            }
            players.forEach { player ->
                val membership = tx.get(teamRef.collection("membresiasEquipo").document(player.membershipId))
                check(membership.getString("estado") == "ACTIVA" &&
                    (membership.getString("jugadorId") ?: membership.getString("jugadorUid")
                        ?: membership.id) == player.jugadorId &&
                    membership.getString("jugadorUid") == player.jugadorUid) {
                    "Un jugador ya no tiene membresía activa."
                }
                val sports = tx.get(teamRef.collection("fichasPlantel").document(player.membershipId))
                check(sports.getLong("numero")?.toString() == player.numero &&
                    sports.getString("posicion") == player.posicion) {
                    "La ficha deportiva cambió. Vuelve a cargar la alineación."
                }
            }
            val execution = match.getString("ejecucionId") ?: "inicial"
            players.forEach { player ->
                val fields = mutableMapOf<String, Any?>(
                    "jugadorId" to player.jugadorId, "nombre" to player.nombre.trim(),
                    "numero" to player.numero.toLong(), "equipoId" to equipoId,
                    "posicion" to player.posicion.trim(), "jugadorUid" to player.jugadorUid,
                    "membresiaId" to player.membershipId,
                    "editadoPor" to fresh.uid, "editadoEn" to FieldValue.serverTimestamp()
                )
                val playerRef = matchRef.collection("jugadores").document(player.jugadorId)
                val existing = existingPlayers.getValue(player.jugadorId)
                if (!existing.exists() || !existing.contains("creadoPor")) {
                    fields["creadoPor"] = fresh.uid
                    fields["creadoEn"] = FieldValue.serverTimestamp()
                }
                if (existing.exists()) tx.update(playerRef, fields) else tx.set(playerRef, fields)
            }
            val lineup = mutableMapOf<String, Any?>(
                "jugadorIds" to players.map { it.jugadorId },
                "titulares" to players.filter { it.titular }.map {
                    mapOf("jugadorId" to it.jugadorId, "posicion" to it.posicion.trim())
                },
                "suplentes" to players.filterNot { it.titular }.map { it.jugadorId },
                "posiciones" to players.associate { it.jugadorId to it.posicion.trim() },
                "confirmada" to true, "ejecucionId" to execution,
                "editadoPor" to fresh.uid, "editadoEn" to FieldValue.serverTimestamp()
            )
            if (!oldLineup.exists()) {
                lineup["creadoPor"] = fresh.uid
                lineup["creadoEn"] = FieldValue.serverTimestamp()
                tx.set(lineupRef, lineup)
            } else tx.update(lineupRef, lineup)
        }.await()
    }

    suspend fun save(
        access: SchedulingAccess, equipoId: String, draft: MatchScheduleDraft, partidoId: String? = null
    ): MatchContext {
        MatchScheduleValidation.validate(draft)
        val fresh = refreshAccess(access)
        check(fresh.isAdmin) { "Solo un administrador puede programar o editar." }
        requireId(equipoId)
        partidoId?.let(::requireId)
        val matchRef = partidoId?.let { team(fresh.academiaId, equipoId).collection("partidos").document(it) }
            ?: team(fresh.academiaId, equipoId).collection("partidos").document()
        val reservations = academy(fresh.academiaId).collection("reservasHorario")
        db.runTransaction { tx ->
            authorizeAdmin(tx, fresh, equipoId)
            MatchScheduleValidation.validate(draft)
            val teamDoc = tx.get(team(fresh.academiaId, equipoId))
            val old = tx.get(matchRef)
            if (partidoId != null) {
                requireEditable(old)
                val oldRivalId = if (old.getString("equipoLocalId") == equipoId) {
                    old.getString("equipoVisitanteId")
                } else {
                    check(old.getString("equipoVisitanteId") == equipoId) {
                        "El partido no corresponde al equipo seleccionado."
                    }
                    old.getString("equipoLocalId")
                }
                MatchScheduleValidation.requireSameExternalRival(oldRivalId, draft.rivalId)
            } else check(!old.exists())
            val oldIds = if (old.exists()) oldReservationIds(old, equipoId) else emptyList()
            val start = draft.fechaMillis / MatchScheduleValidation.SLOT_MS
            val newIds = MatchScheduleValidation.reservationIds(equipoId, draft.canchaId, start)
            // Firestore requires all reads (including the old/new union) before any writes.
            val snapshots = (oldIds + newIds).distinct().associateWith { tx.get(reservations.document(it)) }
            newIds.forEach { id ->
                val reserved = snapshots.getValue(id)
                check(!reserved.exists() || (id in oldIds && reserved.getString("partidoId") == matchRef.id)) {
                    "Horario ocupado para el equipo o la cancha. Elige otro horario."
                }
            }
            oldIds.filter { it !in newIds }.forEach { id ->
                if (snapshots.getValue(id).getString("partidoId") == matchRef.id) tx.delete(reservations.document(id))
            }
            newIds.forEachIndexed { index, id ->
                tx.set(reservations.document(id), mapOf(
                    "partidoId" to matchRef.id, "equipoId" to equipoId, "canchaId" to draft.canchaId,
                    "slot" to (start + index / 2), "creadoPor" to fresh.uid,
                    "creadoEn" to FieldValue.serverTimestamp()
                ))
            }
            val local = draft.condicion == "LOCAL"
            val name = teamDoc.getString("nombre") ?: equipoId
            val fields = mutableMapOf<String, Any?>(
                "academiaId" to fresh.academiaId, "equipoId" to equipoId,
                "equipoLocalId" to if (local) equipoId else draft.rivalId,
                "equipoLocalNombre" to if (local) name else draft.rivalNombre.trim(),
                "equipoVisitanteId" to if (local) draft.rivalId else equipoId,
                "equipoVisitanteNombre" to if (local) draft.rivalNombre.trim() else name,
                "condicion" to draft.condicion, "fecha" to Timestamp(Date(draft.fechaMillis)),
                "slotInicio" to start, "duracionMinutos" to MatchScheduleValidation.DURATION_MINUTES,
                "canchaId" to draft.canchaId, "ubicacion" to draft.ubicacion.trim(),
                "editadoPor" to fresh.uid, "editadoEn" to FieldValue.serverTimestamp()
            )
            if (old.exists()) tx.update(matchRef, fields)
            else {
                fields.putAll(mapOf(
                    "estado" to "PROGRAMADO", "fase" to "SIN_INICIAR", "periodo" to 1L,
                    "relojBaseMs" to 0L, "relojInicioEn" to null, "ejecucionId" to "inicial",
                    "revisionEventos" to 0L,
                    "creadoPor" to fresh.uid, "creadoEn" to FieldValue.serverTimestamp()
                ))
                tx.set(matchRef, fields)
            }
        }.await()
        return MatchContext(fresh.academiaId, equipoId, matchRef.id)
    }

    suspend fun cancel(access: SchedulingAccess, equipoId: String, partidoId: String) {
        val fresh = refreshAccess(access)
        check(fresh.isAdmin) { "Solo un administrador puede cancelar." }
        requireId(equipoId)
        requireId(partidoId)
        val ref = team(fresh.academiaId, equipoId).collection("partidos").document(partidoId)
        val reservations = academy(fresh.academiaId).collection("reservasHorario")
        db.runTransaction { tx ->
            authorizeAdmin(tx, fresh, equipoId)
            val match = tx.get(ref)
            requireEditable(match)
            val old = oldReservationIds(match, equipoId).associateWith { tx.get(reservations.document(it)) }
            old.forEach { (id, snapshot) ->
                if (snapshot.getString("partidoId") == partidoId) tx.delete(reservations.document(id))
            }
            tx.update(ref, mapOf("estado" to "CANCELADO", "canceladoEn" to FieldValue.serverTimestamp(),
                "editadoPor" to fresh.uid,
                "editadoEn" to FieldValue.serverTimestamp()))
        }.await()
    }

    private fun authorizeAdmin(tx: Transaction, access: SchedulingAccess, equipoId: String) {
        check(auth.currentUser?.uid == access.uid) { "La sesión cambió." }
        val account = tx.get(db.collection("accesos").document(access.uid))
        val member = tx.get(academy(access.academiaId).collection("miembros").document(access.uid))
        check(accessFrom(access.uid, access.academiaId, account, member, access.demoFallback).isAdmin)
        check(tx.get(team(access.academiaId, equipoId)).getString("estado") == "ACTIVO") {
            "El equipo no está activo."
        }
    }

    private fun requireEditable(doc: DocumentSnapshot) {
        check(doc.exists() && doc.getString("estado") == "PROGRAMADO" &&
            doc.getString("fase") == "SIN_INICIAR" &&
            (doc.getLong("relojBaseMs") ?: 0L) == 0L && doc.get("relojInicioEn") == null &&
            (doc.getLong("revisionEventos") ?: 0L) == 0L) {
            "Solo se puede editar o cancelar un partido programado, sin inicio ni eventos."
        }
    }

    private fun oldReservationIds(doc: DocumentSnapshot, equipoId: String): List<String> {
        val slot = doc.getLong("slotInicio") ?: return emptyList()
        val cancha = doc.getString("canchaId") ?: return emptyList()
        check(doc.getLong("duracionMinutos") == MatchScheduleValidation.DURATION_MINUTES) {
            "La reserva anterior usa una duración incompatible."
        }
        return MatchScheduleValidation.reservationIds(equipoId, cancha, slot)
    }
}
