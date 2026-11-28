package com.example.sportprog3.presentation.match

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sportprog3.data.remote.FinishedMatch
import com.example.sportprog3.data.remote.MatchSummary
import com.example.sportprog3.data.remote.MatchSummaryRepository
import com.example.sportprog3.data.remote.MatchSummaryRules
import com.example.sportprog3.data.remote.NvidiaAiClient
import com.example.sportprog3.data.remote.SchedulingAccess
import com.example.sportprog3.data.remote.SummarySource
import com.example.sportprog3.presentation.components.Badge
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.EventLine
import com.example.sportprog3.presentation.components.Eyebrow
import com.example.sportprog3.presentation.components.MockCard
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.PrimaryAction
import com.example.sportprog3.presentation.components.SecondaryAction
import com.example.sportprog3.presentation.components.SectionTitle
import com.example.sportprog3.presentation.components.SoftDivider
import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.Muted
import com.example.sportprog3.ui.theme.Rose
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
private fun formatDate(millis: Long) =
    if (millis <= 0L) "Sin fecha" else Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateFormat)

@Composable
fun MatchSummaryView() {
    val repository = remember { MatchSummaryRepository() }
    val scope = rememberCoroutineScope()
    var access by remember { mutableStateOf<SchedulingAccess?>(null) }
    var matches by remember { mutableStateOf(emptyList<FinishedMatch>()) }
    var selected by remember { mutableStateOf<FinishedMatch?>(null) }
    var source by remember { mutableStateOf<SummarySource?>(null) }
    var summaries by remember { mutableStateOf(emptyList<MatchSummary>()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showEvents by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var initialPrompt by remember(selected?.context) { mutableStateOf(MatchSummaryRules.DEFAULT_INITIAL_PROMPT) }

    suspend fun guarded(action: String, block: suspend () -> Unit) {
        busy = true
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = matchActionError(action, e)
        } finally {
            busy = false
        }
    }

    LaunchedEffect(refresh) {
        guarded("cargar los partidos finalizados") {
            val loaded = repository.loadAccess()
            access = loaded
            matches = repository.loadFinishedMatches(loaded)
        }
    }
    LaunchedEffect(selected, refresh) {
        val match = selected ?: return@LaunchedEffect
        val currentAccess = access ?: return@LaunchedEffect
        source = null
        summaries = emptyList()
        guarded("cargar los eventos del partido") {
            source = repository.loadSource(match.context)
            summaries = repository.loadSummaries(match.context, currentAccess)
        }
    }

    Eyebrow("US-016 · CRÓNICA CON IA")
    SectionTitle("Resumen narrativo del partido", "NVIDIA · ${NvidiaAiClient.model.substringAfter('/')}")
    Notice("Solo el Entrenador asignado genera y aprueba crónicas. La IA recibe únicamente eventos vigentes " +
        "(no anulados) del partido FINALIZADO; no se envían UIDs, correos ni datos de perfil.")
    if (!NvidiaAiClient.isConfigured) {
        Notice("Falta NVIDIA_API_KEY en nvidia.properties: la generación está deshabilitada.", warning = true)
    }
    message.takeIf(String::isNotBlank)?.let { Body(it, if (isMatchError(it) || it.startsWith("Corrige")) Rose else Forest) }
    if (busy) Body("Procesando…", Muted)

    val match = selected
    if (match == null) {
        SectionTitle("Partidos finalizados", "${matches.size}")
        SecondaryAction("Actualizar lista", onClick = { message = ""; refresh++ })
        if (!busy && matches.isEmpty()) Body("No hay partidos FINALIZADOS en tus equipos.")
        matches.forEach { item ->
            MockCard {
                Text("${item.equipoNombre} vs ${item.rivalNombre}", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
                Body("${item.condicion} · ${formatDate(item.fechaMillis)}", Muted)
                PrimaryAction("Ver eventos y resumen IA", enabled = !busy, onClick = {
                    message = ""
                    showEvents = false
                    selected = item
                })
            }
        }
        return
    }

    SecondaryAction("← Volver a partidos finalizados", onClick = {
        selected = null
        source = null
        message = ""
    })
    val src = source
    MockCard(containerColor = Forest) {
        Eyebrow("PARTIDO FINALIZADO", MaterialTheme.colorScheme.tertiary)
        Text(
            if (src != null) "${src.local} ${src.golesLocal} — ${src.golesVisitante} ${src.visitante}"
            else "${match.equipoNombre} vs ${match.rivalNombre}",
            color = androidx.compose.ui.graphics.Color.White,
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black
        )
        Body(formatDate(match.fechaMillis), androidx.compose.ui.graphics.Color.White.copy(alpha = .8f))
    }
    if (src != null) {
        Notice("Fuente: ${src.eventos.size} eventos registrados no anulados · revisión ${src.revisionEventos}.")
        SecondaryAction(if (showEvents) "Ocultar eventos fuente" else "Ver eventos fuente (${src.eventos.size})",
            onClick = { showEvents = !showEvents })
        if (showEvents) MockCard {
            if (src.eventos.isEmpty()) Body("Sin eventos registrados.")
            src.eventos.forEachIndexed { index, e ->
                EventLine("${e.minuto}′", e.tipo, listOf(
                    e.equipo, e.jugador, e.sale.takeIf(String::isNotBlank)?.let { "sale $it" },
                    e.entra.takeIf(String::isNotBlank)?.let { "entra $it" }, e.observaciones
                ).filterNot { it.isNullOrBlank() }.joinToString(" · ").ifBlank { "Partido" })
                if (index < src.eventos.lastIndex) SoftDivider()
            }
        }
        if (access?.isAdmin != true) {
            OutlinedTextField(
                value = initialPrompt,
                onValueChange = { initialPrompt = it.take(MatchSummaryRules.MAX_INITIAL_PROMPT) },
                enabled = !busy,
                label = { Text("Prompt inicial para la IA (opcional)") },
                placeholder = { Text("Ej.: Usa un tono deportivo y destaca los momentos decisivos.") },
                supportingText = {
                    Text("${initialPrompt.length}/${MatchSummaryRules.MAX_INITIAL_PROMPT}. " +
                        "Se enviará a NVIDIA. No incluyas datos personales sensibles ni hechos nuevos.")
                },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 6
            )
            PrimaryAction(
                text = if (busy) "Generando con IA…" else "Generar resumen con IA",
                enabled = !busy && NvidiaAiClient.isConfigured && src.eventos.isNotEmpty(),
                onClick = {
                    val prompt = initialPrompt
                    message = "Enviando ${src.eventos.size} eventos a NVIDIA…"
                    scope.launch {
                        guarded("generar el resumen") {
                            repository.generate(src, prompt)
                            message = "Borrador generado. Revísalo, edítalo y apruébalo."
                            refresh++
                        }
                    }
                }
            )
        }
    }

    val activeDraft = summaries.firstOrNull { it.estado != "PUBLICADO" }
    val publishedSummaries = summaries.filter { it.estado == "PUBLICADO" }

    if (activeDraft != null && access?.isAdmin != true) {
        SectionTitle("Borrador generado por IA")
        SummaryCard(activeDraft, src, canApprove = true, busy = busy) { text ->
            val current = selected ?: return@SummaryCard
            scope.launch {
                guarded("aprobar el resumen") {
                    val fresh = repository.loadSource(current.context)
                    source = fresh
                    repository.approve(fresh, activeDraft.id, text)
                    message = "Resumen aprobado y publicado."
                    refresh++
                }
            }
        }
    }

    SectionTitle("Crónica publicada del partido", "${publishedSummaries.size}")
    if (!busy && publishedSummaries.isEmpty()) Body("Aún no hay una crónica aprobada y publicada para este partido.")
    publishedSummaries.forEach { summary ->
        SummaryCard(summary, src, canApprove = false, busy = busy) { _ -> }
    }
}

@Composable
private fun SummaryCard(
    summary: MatchSummary,
    source: SummarySource?,
    canApprove: Boolean,
    busy: Boolean,
    onApprove: (String) -> Unit
) {
    var draft by remember(summary.id) { mutableStateOf(summary.textoOriginal) }
    MockCard {
        Badge(if (summary.estado == "PUBLICADO") "PUBLICADO" else "BORRADOR IA")
        Body("Generado ${formatDate(summary.generadoEn)} · ${summary.modelo.ifBlank { "modelo no registrado" }} · " +
            "${summary.eventosFuente} eventos fuente", Muted)
        Body("Generado a partir de eventos registrados del partido.", Muted)
        Text("Texto original de la IA", fontWeight = FontWeight.Bold)
        Text(summary.textoOriginal, style = MaterialTheme.typography.bodyMedium)
        if (summary.estado == "PUBLICADO") {
            SoftDivider()
            Text("Texto aprobado", fontWeight = FontWeight.Bold)
            Text(summary.textoAprobado, style = MaterialTheme.typography.bodyLarge)
        } else if (canApprove) {
            SoftDivider()
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(MatchSummaryRules.MAX_TEXT) },
                label = { Text("Editar crónica antes de aprobar") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp)
            )
            val issues = source?.let { MatchSummaryRules.validate(draft, it) }.orEmpty()
            if (issues.isEmpty()) Body("Sin hechos fuera de los eventos detectados.", Forest)
            else issues.forEach { Body("⚠ $it", Rose) }
            PrimaryAction(
                text = "Aprobar y publicar",
                enabled = !busy && source != null && issues.isEmpty(),
                onClick = { onApprove(draft) }
            )
        }
    }
}
