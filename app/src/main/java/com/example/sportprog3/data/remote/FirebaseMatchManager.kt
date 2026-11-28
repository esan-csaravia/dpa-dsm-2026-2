package com.example.sportprog3.data.remote

import com.example.sportprog3.data.model.MatchEventModel
import com.example.sportprog3.data.model.MatchLiveModel
import com.example.sportprog3.data.model.PlayerModel
import com.example.sportprog3.data.model.isGoalFor
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

object FirebaseMatchManager {
    const val DEMO_ACADEMY_ID = "academia-demo"
    const val DEMO_TEAM_ID = "los-cedros"
    const val DEMO_MATCH_ID = "partido-demo-001"
    const val MINUTOS_POR_TIEMPO = 45

    private val database by lazy { FirebaseFirestore.getInstance() }

    // Firestore no expone serverTimeOffset; el reloj visual requiere hora automatica.
    fun deviceNow(): Long = System.currentTimeMillis()

    private fun matchRef(matchId: String, academiaId: String, equipoId: String) =
        database.collection("academias").document(academiaId)
            .collection("equipos").document(equipoId)
            .collection("partidos").document(matchId)

    fun enableOfflinePersistence() {
        database.firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
            .build()
    }

    private fun currentUid(): String = FirebaseAuth.getInstance().currentUser?.uid
        ?: throw IllegalStateException("Debes iniciar sesion para registrar cambios.")

    fun observeOperatorPermission(
        academiaId: String,
        equipoId: String,
        onChanged: (Boolean, String?) -> Unit
    ): () -> Unit {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            onChanged(false, "Debes iniciar sesión para operar el partido.")
            return {}
        }

        var profile: DocumentSnapshot? = null
        var account: DocumentSnapshot? = null
        var assignment: DocumentSnapshot? = null
        var listenerError: String? = null

        fun updatePermission() {
            if (listenerError != null) {
                onChanged(false, listenerError)
                return
            }
            val user = profile ?: return
            val access = account ?: return
            val teamAssignment = assignment ?: return
            when {
                !user.exists() -> onChanged(false, "No se encontró tu perfil.")
                user.getString("rol") != "Entrenador" ->
                    onChanged(false, "Solo el Entrenador asignado puede operar el partido.")
                user.getString("academiaId").orEmpty().trim().let {
                    it.isNotEmpty() && it != academiaId
                } -> onChanged(false, "Tu perfil pertenece a otra academia.")
                access.getString("estadoCuenta") != "ACTIVA" ->
                    onChanged(false, "Tu cuenta no está activa.")
                teamAssignment.getString("estado") != "ACTIVA" ||
                    teamAssignment.getString("entrenadorUid") != uid ->
                    onChanged(false, "Necesitas una asignación activa como Entrenador para este equipo.")
                else -> onChanged(true, null)
            }
        }

        fun listen(path: String, onSnapshot: (DocumentSnapshot?) -> Unit) =
            database.document(path).addSnapshotListener { snapshot, error ->
                if (error != null) {
                    listenerError = "No se pudo verificar tu permiso: ${error.localizedMessage ?: "error de Firestore"}"
                } else {
                    onSnapshot(snapshot)
                }
                updatePermission()
            }

        val userListener = listen("usuarios/$uid") { profile = it }
        val accountListener = listen("accesos/$uid") { account = it }
        val assignmentListener = listen(
            "academias/$academiaId/equipos/$equipoId/asignacionesEntrenador/$uid"
        ) { assignment = it }
        return {
            userListener.remove()
            accountListener.remove()
            assignmentListener.remove()
        }
    }

    private fun eventoMap(
        eventoId: String,
        tipo: String,
        minuto: Int,
        periodo: Int,
        equipoId: String,
        jugadorId: String = "",
        jugadorNombre: String = "",
        asistenciaId: String = "",
        asistenciaNombre: String = "",
        observaciones: String = "",
        ejecucionId: String = "inicial"
    ) = mapOf(
        "eventoId" to eventoId,
        "tipo" to tipo,
        "minuto" to minuto,
        "periodo" to periodo,
        "equipoId" to equipoId,
        "jugadorId" to jugadorId,
        "jugadorNombre" to jugadorNombre,
        "asistenciaId" to asistenciaId,
        "asistenciaNombre" to asistenciaNombre,
        "observaciones" to observaciones,
        "ejecucionId" to ejecucionId,
        "creadoPor" to currentUid(),
        "creadoEn" to FieldValue.serverTimestamp(),
        "editadoPor" to currentUid(),
        "editadoEn" to FieldValue.serverTimestamp(),
        "anulado" to false
    )

    suspend fun registerEvent(
        matchId: String,
        tipo: String,
        minuto: Int,
        periodo: Int,
        equipoId: String,
        jugadorId: String = "",
        jugadorNombre: String = "",
        asistenciaId: String = "",
        asistenciaNombre: String = "",
        observaciones: String = "",
        academiaId: String,
        equipoContextoId: String,
        ejecucionId: String
    ): Result<Unit> = writeResult {
        require(minuto in 0..180) { "El minuto debe estar entre 0 y 180." }
        require(periodo in 1..2) { "Periodo invalido." }
        require(tipo in MATCH_EVENT_TYPES) { "Tipo de evento no valido." }
        requireMatchOperator(academiaId, equipoContextoId)
        val ref = matchRef(matchId, academiaId, equipoContextoId)
        val eventRef = ref.collection("eventos").document()
        val uid = currentUid()
        database.runTransaction { transaction ->
            val match = transaction.get(ref)
            check(match.exists()) { "El partido no existe." }
            check((match.getString("ejecucionId") ?: "inicial") == ejecucionId) {
                "El partido fue reiniciado. Recarga antes de continuar."
            }
            check(match.getString("fase") in listOf("PRIMER_TIEMPO", "SEGUNDO_TIEMPO")) {
                "El partido no está en juego."
            }
            check(match.getString("estado") !in listOf("FINALIZADO", "CANCELADO")) {
                "El partido ya no admite eventos."
            }
            check((match.getLong("periodo") ?: 1L).toInt() == periodo) {
                "El periodo del partido cambió. Actualiza la pantalla."
            }
            check(equipoId == match.getString("equipoLocalId") ||
                equipoId == match.getString("equipoVisitanteId")) {
                "El equipo seleccionado no pertenece a este partido."
            }
            val eventData = eventoMap(
                eventRef.id, tipo, minuto, periodo, equipoId, jugadorId, jugadorNombre,
                asistenciaId, asistenciaNombre, observaciones, ejecucionId
            ).toMutableMap()
            eventData["creadoPor"] = uid
            eventData["editadoPor"] = uid
            transaction.update(ref, mapOf(
                "revisionEventos" to FieldValue.increment(1),
                "editadoPor" to uid,
                "editadoEn" to FieldValue.serverTimestamp()
            ))
            transaction.set(eventRef, eventData)
        }.await()
    }

    suspend fun actualizarEvento(
        matchId: String,
        eventoId: String,
        minuto: Int,
        equipoId: String,
        jugadorId: String,
        jugadorNombre: String,
        observaciones: String,
        academiaId: String = DEMO_ACADEMY_ID,
        equipoContextoId: String = DEMO_TEAM_ID
    ): Result<Unit> = writeResult {
        requireMatchOperator(academiaId, equipoContextoId)
        val ref = matchRef(matchId, academiaId, equipoContextoId)
        database.batch().update(ref, mapOf(
            "revisionEventos" to FieldValue.increment(1),
            "editadoPor" to currentUid(), "editadoEn" to FieldValue.serverTimestamp()
        )).update(ref.collection("eventos").document(eventoId),
            mapOf(
                "minuto" to minuto,
                "equipoId" to equipoId,
                "jugadorId" to jugadorId,
                "jugadorNombre" to jugadorNombre,
                "observaciones" to observaciones,
                "editadoPor" to currentUid(),
                "editadoEn" to FieldValue.serverTimestamp()
            )
        ).commit().await()
    }

    fun observePlayers(
        matchId: String,
        onPlayersChanged: (List<PlayerModel>) -> Unit,
        onError: (String) -> Unit,
        academiaId: String = DEMO_ACADEMY_ID,
        equipoContextoId: String = DEMO_TEAM_ID
    ): () -> Unit {
        val ref = matchRef(matchId, academiaId, equipoContextoId)
        var players = emptyList<PlayerModel>()
        var execution: String? = null
        var lineupExecution: String? = null
        var confirmed = false
        var selectedIds = emptyList<String>()
        fun emit() {
            val eligible = LineupPreparationPolicy.eligibleIds(confirmed, lineupExecution, execution, selectedIds)
            onPlayersChanged(players.filter { it.jugadorId in eligible }.sortedBy { it.numero })
        }
        fun fail(message: String) {
            onPlayersChanged(emptyList())
            onError(message)
        }
        val matchListener = ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                execution = null
                fail(error.message ?: "No se pudo consultar el partido.")
            } else {
                execution = snapshot?.takeIf { it.exists() }?.let { it.getString("ejecucionId") ?: "inicial" }
                emit()
            }
        }
        val lineupListener = ref.collection("alineaciones").document("inicial")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    confirmed = false
                    fail(error.message ?: "No se pudo consultar la alineación.")
                } else {
                    confirmed = snapshot?.getBoolean("confirmada") == true
                    lineupExecution = snapshot?.getString("ejecucionId")
                    selectedIds = (snapshot?.get("jugadorIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    emit()
                }
            }
        val playerListener = ref.collection("jugadores")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    players = emptyList()
                    fail(error.message ?: "No se pudo consultar el plantel.")
                } else if (snapshot != null) {
                    try {
                        players = snapshot.documents.map {
                            PlayerModel(
                                jugadorId = it.id,
                                nombre = it.getString("nombre").orEmpty(),
                                numero = (it.getLong("numero") ?: 0L).toInt(),
                                equipoId = it.getString("equipoId").orEmpty()
                            )
                        }
                        emit()
                    } catch (e: RuntimeException) {
                        players = emptyList()
                        fail("Plantel con formato invalido: ${e.message}")
                    }
                }
            }
        return { matchListener.remove(); lineupListener.remove(); playerListener.remove() }
    }

    suspend fun cambiarFase(
        matchId: String,
        fase: String,
        periodo: Int,
        relojBaseMs: Long,
        tipoEvento: String,
        finalizarPartido: Boolean = false,
        academiaId: String = DEMO_ACADEMY_ID,
        equipoContextoId: String = DEMO_TEAM_ID,
        ejecucionId: String = "inicial"
    ): Result<Unit> = writeResult {
        requireMatchOperator(academiaId, equipoContextoId)
        require(tipoEvento in MATCH_EVENT_TYPES) { "Tipo de evento no valido." }
        val ref = matchRef(matchId, academiaId, equipoContextoId)
        val eventRef = ref.collection("eventos").document()
        val updates = mutableMapOf<String, Any?>(
            "fase" to fase,
            "periodo" to periodo,
            "relojBaseMs" to relojBaseMs,
            "revisionEventos" to FieldValue.increment(1),
            "relojInicioEn" to if (fase in listOf("PRIMER_TIEMPO", "SEGUNDO_TIEMPO")) {
                FieldValue.serverTimestamp()
            } else null,
            "editadoPor" to currentUid(),
            "editadoEn" to FieldValue.serverTimestamp()
        )
        if (finalizarPartido) {
            updates["estado"] = "FINALIZADO"
            updates["finalizadoEn"] = FieldValue.serverTimestamp()
        }
        database.runTransaction { transaction ->
            val current = transaction.get(ref)
            check(current.exists()) { "El partido no existe." }
            check((current.getString("ejecucionId") ?: "inicial") == ejecucionId) {
                "El partido fue reiniciado. Recarga antes de continuar."
            }
            val previousPhase = current.getString("fase")
            val allowed = when (fase) {
                "PRIMER_TIEMPO" -> previousPhase == "SIN_INICIAR"
                "ENTRETIEMPO" -> previousPhase == "PRIMER_TIEMPO"
                "SEGUNDO_TIEMPO" -> previousPhase == "ENTRETIEMPO"
                "FINALIZADO" -> previousPhase == "SEGUNDO_TIEMPO"
                else -> false
            }
            check(allowed && current.getString("estado") !in listOf("FINALIZADO", "CANCELADO")) {
                "El estado del partido cambio. Revisa el reloj antes de continuar."
            }
            if (fase == "PRIMER_TIEMPO") {
                val lineup = transaction.get(ref.collection("alineaciones").document("inicial"))
                check(LineupPreparationPolicy.canStart(
                    lineup.getBoolean("confirmada") == true,
                    lineup.getString("ejecucionId"),
                    ejecucionId
                )) { "Confirma la alineación inicial de esta ejecución antes de iniciar el partido." }
                val rawIds = lineup.get("jugadorIds") as? List<*>
                check(rawIds != null && rawIds.size in 1..16 && rawIds.all { it is String }) {
                    "La alineación no tiene jugadores válidos. Confírmala nuevamente."
                }
                val ids = rawIds.filterIsInstance<String>()
                check(ids.distinct().size == ids.size && ids.all { it.isNotBlank() && '/' !in it }) {
                    "La alineación contiene jugadores inválidos o duplicados."
                }
                val teamRef = database.collection("academias").document(academiaId)
                    .collection("equipos").document(equipoContextoId)
                ids.forEach { id ->
                    val player = transaction.get(ref.collection("jugadores").document(id))
                    val membershipId = player.getString("membresiaId").orEmpty()
                    check(membershipId.isNotBlank() && '/' !in membershipId &&
                        player.getString("jugadorId") == id && player.getString("equipoId") == equipoContextoId) {
                        "Un jugador de la alineación no tiene una ficha válida. Confírmala nuevamente."
                    }
                    val membership = transaction.get(teamRef.collection("membresiasEquipo").document(membershipId))
                    check(membership.getString("estado") == "ACTIVA" &&
                        (membership.getString("jugadorId") ?: membership.getString("jugadorUid")
                            ?: membership.id) == id &&
                        membership.getString("jugadorUid") == player.getString("jugadorUid")) {
                        "Un jugador de la alineación ya no tiene membresía activa. Revisa la alineación."
                    }
                }
            }
            if (current.getString("estado") != "EN_VIVO") updates["estado"] = fase
            transaction.update(ref, updates)
            transaction.set(
                eventRef,
                eventoMap(eventRef.id, tipoEvento, (relojBaseMs / 60_000).toInt(), periodo, "", ejecucionId = ejecucionId)
            )
        }.await()
    }

    suspend fun reiniciarPartido(
        matchId: String,
        ejecucionId: String,
        academiaId: String = DEMO_ACADEMY_ID,
        equipoContextoId: String = DEMO_TEAM_ID
    ): Result<Unit> = writeResult {
        requireMatchOperator(academiaId, equipoContextoId)
        val ref = matchRef(matchId, academiaId, equipoContextoId)
        val nextId = UUID.randomUUID().toString()
        val uid = currentUid()
        database.runTransaction { transaction ->
            val current = transaction.get(ref)
            check(current.exists()) { "El partido no existe." }
            check((current.getString("ejecucionId") ?: "inicial") == ejecucionId) {
                "Otro usuario ya reinicio el partido. Recarga la pantalla."
            }
            check(current.getString("estado") != "CANCELADO") { "Un partido cancelado no se puede reiniciar." }
            val archive = current.data.orEmpty().toMutableMap()
            archive["ejecucionId"] = ejecucionId
            archive["archivadoPor"] = uid
            archive["archivadoEn"] = FieldValue.serverTimestamp()
            archive["siguienteEjecucionId"] = nextId
            transaction.set(ref.collection("ejecuciones").document(ejecucionId), archive)
            transaction.update(ref, mapOf(
                "estado" to "PROGRAMADO", "fase" to "SIN_INICIAR", "periodo" to 1,
                "relojBaseMs" to 0L, "relojInicioEn" to null,
                "finalizadoEn" to FieldValue.delete(),
                "ejecucionId" to nextId,
                "revisionEventos" to 0L,
                "editadoPor" to uid, "editadoEn" to FieldValue.serverTimestamp()
            ))
        }.await()
    }

    fun observeMatch(
        matchId: String,
        onLiveChanged: (MatchLiveModel?) -> Unit,
        onEventsChanged: (List<MatchEventModel>) -> Unit,
        onError: (String) -> Unit,
        academiaId: String = DEMO_ACADEMY_ID,
        equipoContextoId: String = DEMO_TEAM_ID
    ): () -> Unit {
        val ref = matchRef(matchId, academiaId, equipoContextoId)
        val liveListener = ref.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                onError(error.message ?: "No se pudo consultar el partido.")
            } else if (snapshot != null) {
                try {
                    if (snapshot.exists()) {
                        onLiveChanged(MatchFirestoreMapper.live(snapshot.estimatedData()))
                    } else {
                        onLiveChanged(null)
                        if (!snapshot.metadata.isFromCache) {
                            onError("El partido no existe en el servidor. Selecciona otro en Partidos.")
                        }
                    }

                } catch (e: RuntimeException) {
                    onError("Partido con formato invalido: ${e.message}")
                }
            }
        }
        val eventsListener = ref.collection("eventos").addSnapshotListener { snapshot, error ->
            if (error != null) {
                onError(error.message ?: "No se pudo consultar la cronologia.")
            } else if (snapshot != null) {
                try {
                    onEventsChanged(snapshot.documents.map {
                        MatchFirestoreMapper.event(it.id, it.estimatedData())
                    }.sortedWith(MatchFirestoreMapper.eventOrder))
                } catch (e: RuntimeException) {
                    onError("Eventos con formato invalido: ${e.message}")
                }
            }
        }
        return {
            liveListener.remove()
            eventsListener.remove()
        }
    }

    fun observeExecutions(
        context: MatchContext,
        onChanged: (List<MatchLiveModel>) -> Unit,
        onError: (String) -> Unit
    ): () -> Unit {
        val listener = matchRef(context.partidoId, context.academiaId, context.equipoId)
            .collection("ejecuciones").addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.message ?: "No se pudo consultar el historial.")
                } else if (snapshot != null) {
                    try {
                        onChanged(snapshot.documents.sortedByDescending {
                            it.getTimestamp("archivadoEn")?.toDate()?.time ?: 0L
                        }.map { MatchFirestoreMapper.live(it.estimatedData()) })
                    } catch (e: RuntimeException) {
                        onError("Historial con formato invalido: ${e.message}")
                    }
                }
            }
        return { listener.remove() }
    }

    private fun DocumentSnapshot.estimatedData(): Map<String, Any?> =
        getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: throw IllegalStateException("El documento $id no contiene datos.")

    private suspend fun requireMatchOperator(academiaId: String, equipoId: String) {
        val uid = currentUid()
        val user = database.collection("usuarios").document(uid).get(Source.SERVER).await()
        check(user.exists()) { "No se encontró tu perfil." }
        check(user.getString("rol") == "Entrenador") {
            "Solo el Entrenador asignado puede operar el partido."
        }
        val profileAcademy = user.getString("academiaId").orEmpty().trim()
        check(profileAcademy.isEmpty() || profileAcademy == academiaId) {
            "Tu perfil pertenece a otra academia."
        }
        val account = database.collection("accesos").document(uid).get(Source.SERVER).await()
        check(account.getString("estadoCuenta") == "ACTIVA") { "Tu cuenta no está activa." }
        val assignment = database.collection("academias").document(academiaId)
            .collection("equipos").document(equipoId)
            .collection("asignacionesEntrenador").document(uid).get(Source.SERVER).await()
        check(assignment.getString("estado") == "ACTIVA" &&
            assignment.getString("entrenadorUid") == uid) {
            "Necesitas una asignación activa como Entrenador para este equipo."
        }
    }

    private suspend fun writeResult(block: suspend () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private val MATCH_EVENT_TYPES = setOf(
        "Gol", "Tarjeta", "Falta", "Penal", "Cambio",
        "Tiro de esquina", "Fuera de juego", "Saque lateral", "Saque de meta",
        "Inicio", "Inicio 2PT", "Fin 1PT", "Fin del partido"
    )

    fun observeConvocatoria(
        academiaId: String,
        equipoId: String,
        partidoId: String,
        onConvocatoriaChanged: (ConvocatoriaModel?) -> Unit,
        onError: (String) -> Unit
    ): () -> Unit {
        val ref = matchRef(partidoId, academiaId, equipoId).collection("convocatorias").document("principal")
        val listener = ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                onError(error.localizedMessage ?: "Error al consultar la convocatoria.")
            } else if (snapshot != null && snapshot.exists()) {
                val data = snapshot.data ?: emptyMap()
                val rawSeleccion = data["seleccion"] as? List<*> ?: emptyList<Any>()
                val items = rawSeleccion.mapNotNull { item ->
                    val map = item as? Map<*, *> ?: return@mapNotNull null
                    ConvocatoriaSeleccionItem(
                        jugadorId = map["jugadorId"] as? String ?: "",
                        membresiaId = map["membresiaId"] as? String ?: "",
                        nombre = map["nombre"] as? String ?: "",
                        dorsal = (map["dorsal"] as? Long)?.toInt() ?: 0,
                        posicion = map["posicion"] as? String ?: "",
                        estado = map["estado"] as? String ?: "Pendiente",
                        comentario = map["comentario"] as? String ?: ""
                    )
                }
                onConvocatoriaChanged(
                    ConvocatoriaModel(
                        academiaId = data["academiaId"] as? String ?: academiaId,
                        equipoId = data["equipoId"] as? String ?: equipoId,
                        partidoId = data["partidoId"] as? String ?: partidoId,
                        rival = data["rival"] as? String ?: "",
                        ubicacion = data["ubicacion"] as? String ?: "",
                        citacionEnTexto = data["citacionEnTexto"] as? String ?: "",
                        limiteRespuestaEnTexto = data["limiteRespuestaEnTexto"] as? String ?: "",
                        estado = data["estado"] as? String ?: "ABIERTA",
                        totalConvocados = (data["totalConvocados"] as? Long)?.toInt() ?: items.size,
                        totalConfirmados = (data["totalConfirmados"] as? Long)?.toInt() ?: items.count { it.estado == "Confirmado" },
                        notas = data["notas"] as? String ?: "",
                        seleccion = items
                    )
                )
            } else {
                onConvocatoriaChanged(null)
            }
        }
        return { listener.remove() }
    }

    suspend fun guardarConvocatoria(
        academiaId: String,
        equipoId: String,
        partidoId: String,
        convocatoria: ConvocatoriaModel
    ): Result<Unit> = writeResult {
        val uid = currentUid()
        val ref = matchRef(partidoId, academiaId, equipoId).collection("convocatorias").document("principal")
        val confirmadosCount = convocatoria.seleccion.count { it.estado.equals("Confirmado", ignoreCase = true) }
        val payload = mapOf(
            "academiaId" to academiaId,
            "equipoId" to equipoId,
            "partidoId" to partidoId,
            "rival" to convocatoria.rival,
            "ubicacion" to convocatoria.ubicacion,
            "citacionEnTexto" to convocatoria.citacionEnTexto,
            "limiteRespuestaEnTexto" to convocatoria.limiteRespuestaEnTexto,
            "estado" to convocatoria.estado,
            "totalConvocados" to convocatoria.seleccion.size,
            "totalConfirmados" to confirmadosCount,
            "notas" to convocatoria.notas,
            "seleccion" to convocatoria.seleccion.map {
                mapOf(
                    "jugadorId" to it.jugadorId,
                    "membresiaId" to it.membresiaId.ifBlank { it.jugadorId },
                    "nombre" to it.nombre,
                    "dorsal" to it.dorsal,
                    "posicion" to it.posicion,
                    "estado" to it.estado,
                    "comentario" to it.comentario
                )
            },
            "editadoPor" to uid,
            "editadoEn" to FieldValue.serverTimestamp()
        )
        ref.set(payload, com.google.firebase.firestore.SetOptions.merge()).await()
    }

    suspend fun responderConvocatoria(
        academiaId: String,
        equipoId: String,
        partidoId: String,
        jugadorId: String,
        nuevoEstado: String,
        comentario: String = ""
    ): Result<Unit> = writeResult {
        val uid = currentUid()
        val ref = matchRef(partidoId, academiaId, equipoId).collection("convocatorias").document("principal")
        database.runTransaction { tx ->
            val snap = tx.get(ref)
            check(snap.exists()) { "La convocatoria aún no ha sido publicada por el cuerpo técnico." }
            val rawSeleccion = snap.get("seleccion") as? List<*> ?: emptyList<Any>()
            val updatedSeleccion = rawSeleccion.map { item ->
                val map = (item as? Map<*, *>)?.toMutableMap() ?: mutableMapOf<Any?, Any?>()
                if (map["jugadorId"] == jugadorId || map["membresiaId"] == jugadorId) {
                    map["estado"] = nuevoEstado
                    map["comentario"] = comentario
                    map["respuestaEn"] = FieldValue.serverTimestamp()
                }
                map
            }
            val confirmados = updatedSeleccion.count {
                val st = (it as? Map<*, *>)?.get("estado") as? String
                st.equals("Confirmado", ignoreCase = true)
            }
            tx.update(ref, mapOf(
                "seleccion" to updatedSeleccion,
                "totalConfirmados" to confirmados,
                "editadoPor" to uid,
                "editadoEn" to FieldValue.serverTimestamp()
            ))
        }.await()
    }

    fun observeActiveMembers(
        academiaId: String,
        equipoId: String,
        onMembersChanged: (List<ConvocatoriaSeleccionItem>) -> Unit,
        onError: (String) -> Unit
    ): () -> Unit {
        val teamRef = database.collection("academias").document(academiaId)
            .collection("equipos").document(equipoId)
        val listener = teamRef.collection("membresiasEquipo")
            .whereEqualTo("estado", "ACTIVA")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.localizedMessage ?: "No se pudieron cargar los miembros del equipo.")
                } else if (snapshot != null) {
                    val members = snapshot.documents.map { doc ->
                        val jId = doc.getString("jugadorId") ?: doc.getString("jugadorUid") ?: doc.id
                        val name = doc.getString("nombreDeportivo") ?: doc.getString("nombre") ?: jId
                        val num = (doc.getLong("dorsal") ?: doc.getLong("numero") ?: 0L).toInt()
                        val pos = doc.getString("posicion") ?: "Jugador"
                        ConvocatoriaSeleccionItem(
                            jugadorId = jId,
                            membresiaId = doc.id,
                            nombre = name,
                            dorsal = num,
                            posicion = pos,
                            estado = "Pendiente"
                        )
                    }.sortedBy { if (it.dorsal > 0) it.dorsal else 99 }
                    onMembersChanged(members)
                }
            }
        return { listener.remove() }
    }

    fun observeTeamStats(
        academiaId: String,
        equipoId: String,
        onStatsChanged: (TeamStatsModel) -> Unit,
        onError: (String) -> Unit
    ): () -> Unit {
        val matchesRef = database.collection("academias").document(academiaId)
            .collection("equipos").document(equipoId)
            .collection("partidos")

        var matchListeners = mutableListOf<() -> Unit>()

        val teamMatchesListener = matchesRef.addSnapshotListener { matchesSnap, error ->
            if (error != null) {
                onError(error.localizedMessage ?: "No se pudieron consultar los partidos.")
                return@addSnapshotListener
            }
            if (matchesSnap == null) return@addSnapshotListener

            matchListeners.forEach { it() }
            matchListeners.clear()

            val matches = matchesSnap.documents
            val matchEventsMap = mutableMapOf<String, List<MatchEventModel>>()
            val matchLiveMap = mutableMapOf<String, MatchLiveModel>()

            fun recalculate() {
                var totalMatches = 0
                var wins = 0
                var draws = 0
                var losses = 0
                var goalsFor = 0
                var goalsAgainst = 0
                var totalYellows = 0
                var totalReds = 0

                val playerStatsMap = mutableMapOf<String, PlayerStatsModel>()

                matches.forEach { mDoc ->
                    val mId = mDoc.id
                    val live = matchLiveMap[mId] ?: MatchFirestoreMapper.live(mDoc.estimatedData())
                    val events = matchEventsMap[mId] ?: emptyList()

                    val isPlayed = live.estado in listOf("FINALIZADO", "EN_VIVO", "PRIMER_TIEMPO", "ENTRETIEMPO", "SEGUNDO_TIEMPO")
                    if (isPlayed) {
                        totalMatches++
                        val homeTeam = live.equipoLocalId
                        val awayTeam = live.equipoVisitanteId
                        val isHome = homeTeam == equipoId

                        val homeScore = events.count { it.isGoalFor(live.ejecucionId, homeTeam) }
                        val awayScore = events.count { it.isGoalFor(live.ejecucionId, awayTeam) }

                        val teamG = if (isHome) homeScore else awayScore
                        val oppG = if (isHome) awayScore else homeScore

                        goalsFor += teamG
                        goalsAgainst += oppG

                        if (live.estado == "FINALIZADO") {
                            when {
                                teamG > oppG -> wins++
                                teamG == oppG -> draws++
                                else -> losses++
                            }
                        }
                    }

                    events.filter { !it.anulado }.forEach { ev ->
                        val pId = ev.jugadorId.ifBlank { ev.jugadorNombre }
                        if (pId.isNotBlank()) {
                            val current = playerStatsMap[pId] ?: PlayerStatsModel(
                                jugadorId = ev.jugadorId,
                                nombre = ev.jugadorNombre.ifBlank { pId },
                                dorsal = 0
                            )

                            var g = current.goles
                            var a = current.asistencias
                            var y = current.tarjetasAmarillas
                            var r = current.tarjetasRojas

                            if (ev.tipo.equals("Gol", ignoreCase = true) && (ev.equipoId.isBlank() || ev.equipoId == equipoId)) {
                                g++
                            }
                            if (ev.tipo.equals("Tarjeta", ignoreCase = true)) {
                                val obs = ev.observaciones.lowercase()
                                if (obs.contains("roja") || obs.contains("red")) {
                                    r++
                                    if (ev.equipoId == equipoId || ev.equipoId.isBlank()) totalReds++
                                } else {
                                    y++
                                    if (ev.equipoId == equipoId || ev.equipoId.isBlank()) totalYellows++
                                }
                            }
                            playerStatsMap[pId] = current.copy(
                                goles = g,
                                asistencias = a,
                                tarjetasAmarillas = y,
                                tarjetasRojas = r
                            )
                        }

                        if (ev.tipo.equals("Gol", ignoreCase = true) && ev.asistenciaNombre.isNotBlank()) {
                            val aId = ev.asistenciaId.ifBlank { ev.asistenciaNombre }
                            val current = playerStatsMap[aId] ?: PlayerStatsModel(
                                jugadorId = ev.asistenciaId,
                                nombre = ev.asistenciaNombre,
                                dorsal = 0
                            )
                            playerStatsMap[aId] = current.copy(asistencias = current.asistencias + 1)
                        }
                    }
                }

                val winPct = if (totalMatches > 0) (wins * 100) / totalMatches else 0
                val sortedPlayers = playerStatsMap.values.sortedWith(
                    compareByDescending<PlayerStatsModel> { it.goles }
                        .thenByDescending { it.asistencias }
                        .thenBy { it.nombre }
                )

                onStatsChanged(
                    TeamStatsModel(
                        equipoId = equipoId,
                        totalPartidos = totalMatches,
                        victorias = wins,
                        empates = draws,
                        derrotas = losses,
                        golesAFavor = goalsFor,
                        golesEnContra = goalsAgainst,
                        diferenciaGoles = goalsFor - goalsAgainst,
                        porcentajeVictorias = winPct,
                        tarjetasAmarillasTotal = totalYellows,
                        tarjetasRojasTotal = totalReds,
                        jugadoresStats = sortedPlayers
                    )
                )
            }

            if (matches.isEmpty()) {
                recalculate()
            } else {
                matches.forEach { mDoc ->
                    val mId = mDoc.id
                    val eventsListener = matchesRef.document(mId).collection("eventos")
                        .addSnapshotListener { eSnap, _ ->
                            if (eSnap != null) {
                                matchEventsMap[mId] = eSnap.documents.map {
                                    MatchFirestoreMapper.event(it.id, it.estimatedData())
                                }
                                recalculate()
                            }
                        }
                    matchListeners.add { eventsListener.remove() }
                }
            }
        }
        return {
            teamMatchesListener.remove()
            matchListeners.forEach { it() }
        }
    }
}

data class ConvocatoriaSeleccionItem(
    val jugadorId: String = "",
    val membresiaId: String = "",
    val nombre: String = "",
    val dorsal: Int = 0,
    val posicion: String = "",
    val estado: String = "Pendiente",
    val comentario: String = ""
)

data class ConvocatoriaModel(
    val academiaId: String = "",
    val equipoId: String = "",
    val partidoId: String = "",
    val rival: String = "",
    val ubicacion: String = "",
    val citacionEnTexto: String = "",
    val limiteRespuestaEnTexto: String = "",
    val estado: String = "ABIERTA",
    val totalConvocados: Int = 0,
    val totalConfirmados: Int = 0,
    val notas: String = "",
    val seleccion: List<ConvocatoriaSeleccionItem> = emptyList()
)

data class PlayerStatsModel(
    val jugadorId: String = "",
    val nombre: String = "",
    val dorsal: Int = 0,
    val posicion: String = "",
    val partidosJugados: Int = 0,
    val goles: Int = 0,
    val asistencias: Int = 0,
    val tarjetasAmarillas: Int = 0,
    val tarjetasRojas: Int = 0
)

data class TeamStatsModel(
    val equipoId: String = "",
    val totalPartidos: Int = 0,
    val victorias: Int = 0,
    val empates: Int = 0,
    val derrotas: Int = 0,
    val golesAFavor: Int = 0,
    val golesEnContra: Int = 0,
    val diferenciaGoles: Int = 0,
    val porcentajeVictorias: Int = 0,
    val tarjetasAmarillasTotal: Int = 0,
    val tarjetasRojasTotal: Int = 0,
    val jugadoresStats: List<PlayerStatsModel> = emptyList()
)
