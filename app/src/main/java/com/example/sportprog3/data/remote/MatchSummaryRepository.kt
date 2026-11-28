package com.example.sportprog3.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

data class FinishedMatch(
    val context: MatchContext,
    val equipoNombre: String,
    val rivalNombre: String,
    val condicion: String,
    val fechaMillis: Long
)

data class MatchSummary(
    val id: String,
    val estado: String,
    val textoOriginal: String,
    val textoAprobado: String,
    val modelo: String,
    val generadoEn: Long,
    val eventosFuente: Int,
    val advertencias: List<String>
)

class MatchSummaryRepository(
    private val scheduling: MatchSchedulingRepository = MatchSchedulingRepository(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private fun matchRef(c: MatchContext) = db.collection("academias").document(c.academiaId)
        .collection("equipos").document(c.equipoId).collection("partidos").document(c.partidoId)

    suspend fun loadAccess(): SchedulingAccess = scheduling.loadAccess()

    suspend fun loadFinishedMatches(access: SchedulingAccess): List<FinishedMatch> =
        scheduling.loadTeams(access).flatMap { team ->
            scheduling.loadMatches(access, team.id).filter { it.estado == "FINALIZADO" }.map {
                FinishedMatch(
                    MatchContext(access.academiaId, team.id, it.id),
                    team.nombre, it.rivalNombre, it.condicion, it.fechaMillis
                )
            }
        }.sortedByDescending { it.fechaMillis }

    suspend fun loadSource(context: MatchContext): SummarySource {
        val ref = matchRef(context)
        val match = ref.get(Source.SERVER).await()
        check(match.exists()) { "El partido no existe." }
        check(match.getString("estado") == "FINALIZADO") {
            "El partido debe estar FINALIZADO antes de generar el resumen."
        }
        val execution = match.getString("ejecucionId") ?: "inicial"
        val localId = match.getString("equipoLocalId").orEmpty()
        val awayId = match.getString("equipoVisitanteId").orEmpty()
        val local = match.getString("equipoLocalNombre") ?: localId
        val away = match.getString("equipoVisitanteNombre") ?: awayId
        val players = ref.collection("jugadores").get(Source.SERVER).await().documents.associate { doc ->
            val number = doc.getLong("numero")
            doc.id to listOfNotNull(number?.let { "#$it" }, doc.getString("nombre")).joinToString(" ")
        }
        fun teamName(id: String) = when (id) { localId -> local; awayId -> away; else -> "" }
        fun player(id: String?) = id?.takeIf { it.isNotBlank() }?.let { players[it] ?: "no identificado" }.orEmpty()
        val events = ref.collection("eventos").get(Source.SERVER).await().documents
            .filter { (it.getString("ejecucionId") ?: "inicial") == execution && it.getBoolean("anulado") != true }
            .map { doc ->
                val playerName = doc.getString("jugadorNombre").orEmpty()
                    .ifBlank { player(doc.getString("jugadorId")) }
                doc.getTimestamp("creadoEn")?.toDate()?.time to SummaryEvent(
                    eventoId = doc.id,
                    tipo = doc.getString("tipo").orEmpty(),
                    minuto = (doc.getLong("minuto") ?: 0L).toInt(),
                    periodo = (doc.getLong("periodo") ?: 1L).toInt(),
                    equipo = teamName(doc.getString("equipoId").orEmpty()),
                    jugador = playerName,
                    sale = player(doc.getString("jugadorSaleId")),
                    entra = player(doc.getString("jugadorEntraId")),
                    observaciones = doc.getString("observaciones").orEmpty()
                )
            }
            .sortedWith(compareBy({ it.second.periodo }, { it.second.minuto }, { it.first ?: 0L }, { it.second.eventoId }))
            .map { it.second }
        val goals = events.filter { it.tipo.equals("Gol", ignoreCase = true) }
        return SummarySource(
            context, execution, match.getLong("revisionEventos") ?: 0L, local, away,
            goals.count { it.equipo == local }, goals.count { it.equipo == away }, events
        )
    }

    suspend fun loadSummaries(context: MatchContext, access: SchedulingAccess): List<MatchSummary> {
        var query: Query = matchRef(context).collection("resumenesIA")
        if (access.isAdmin) query = query.whereEqualTo("estado", "PUBLICADO")
        return query.get(Source.SERVER).await().documents.map { doc ->
            MatchSummary(
                id = doc.id,
                estado = doc.getString("estado").orEmpty(),
                textoOriginal = doc.getString("textoOriginal").orEmpty(),
                textoAprobado = doc.getString("textoAprobado").orEmpty(),
                modelo = doc.getString("modelo").orEmpty(),
                generadoEn = doc.getTimestamp("generadoEn")?.toDate()?.time ?: 0L,
                eventosFuente = (doc.get("eventoIdsVigentes") as? List<*>)?.size ?: 0,
                advertencias = (doc.get("advertencias") as? List<*>)?.filterIsInstance<String>().orEmpty()
            )
        }.sortedByDescending { it.generadoEn }
    }

    suspend fun generate(source: SummarySource, initialPrompt: String = ""): String {
        val uid = auth.currentUser?.uid ?: error("Inicia sesión para generar el resumen.")
        val text = NvidiaAiClient.complete(MatchSummaryRules.systemPrompt, MatchSummaryRules.userPrompt(source, initialPrompt))
            .take(MatchSummaryRules.MAX_TEXT)
        val c = source.context
        val doc = matchRef(c).collection("resumenesIA").document()
        doc.set(mapOf(
            "estado" to "BORRADOR",
            "textoOriginal" to text,
            "textoAprobado" to "",
            "ejecucionId" to source.ejecucionId,
            "revisionEventos" to source.revisionEventos,
            "eventoIdsVigentes" to source.eventos.map { it.eventoId },
            "fuentePartidoPath" to "academias/${c.academiaId}/equipos/${c.equipoId}/partidos/${c.partidoId}",
            "entradaMinimizada" to mapOf(
                "equipos" to listOf(source.local, source.visitante),
                "marcador" to "${source.golesLocal}-${source.golesVisitante}",
                "identidades" to "SOLO_NOMBRES_DEPORTIVOS",
                "incluyeDatosPrivados" to false,
                "eventos" to source.eventos.map {
                    mapOf("eventoId" to it.eventoId, "tipo" to it.tipo, "minuto" to it.minuto,
                        "periodo" to it.periodo, "equipo" to it.equipo, "jugador" to it.jugador,
                        "sale" to it.sale, "entra" to it.entra, "detalle" to it.observaciones.take(200))
                }
            ),
            "advertencias" to MatchSummaryRules.validate(text, source),
            "proveedor" to "NVIDIA_BUILD",
            "modelo" to NvidiaAiClient.model,
            "promptVersion" to MatchSummaryRules.PROMPT_VERSION,
            "generadoPor" to uid,
            "generadoEn" to FieldValue.serverTimestamp()
        )).await()
        return doc.id
    }

    suspend fun approve(source: SummarySource, summaryId: String, text: String) {
        val uid = auth.currentUser?.uid ?: error("Inicia sesión para aprobar el resumen.")
        val issues = MatchSummaryRules.validate(text.trim(), source)
        require(issues.isEmpty()) { "Corrige el texto antes de aprobar: ${issues.joinToString(" ")}" }
        val ref = matchRef(source.context).collection("resumenesIA").document(summaryId)
        db.runTransaction { tx ->
            val current = tx.get(ref)
            check(current.getString("estado") == "BORRADOR") { "Este resumen ya fue publicado." }
            check(current.getLong("revisionEventos") == source.revisionEventos &&
                current.getString("ejecucionId") == source.ejecucionId) {
                "Los eventos cambiaron desde la generación. Genera un nuevo resumen."
            }
            tx.update(ref, mapOf(
                "estado" to "PUBLICADO",
                "textoAprobado" to text.trim(),
                "aprobadoPor" to uid, "aprobadoEn" to FieldValue.serverTimestamp(),
                "publicadoPor" to uid, "publicadoEn" to FieldValue.serverTimestamp()
            ))
        }.await()
    }
}
