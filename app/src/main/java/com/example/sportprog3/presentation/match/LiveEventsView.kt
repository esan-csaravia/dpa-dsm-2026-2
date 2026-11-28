package com.example.sportprog3.presentation.match

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.sportprog3.data.model.MatchEventModel
import com.example.sportprog3.data.model.MatchLiveModel
import com.example.sportprog3.data.model.PlayerModel
import com.example.sportprog3.data.remote.FirebaseMatchManager
import com.example.sportprog3.data.remote.MatchContext
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.Eyebrow
import com.example.sportprog3.presentation.components.EventLine
import com.example.sportprog3.presentation.components.MockCard
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.SecondaryAction
import com.example.sportprog3.presentation.components.SectionTitle
import com.example.sportprog3.presentation.components.SoftDivider
import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.Rose
import kotlinx.coroutines.launch

@Composable
fun LiveEventsView(context: MatchContext) {
    val matchId = context.partidoId
    val scope = rememberCoroutineScope()
    var live by remember { mutableStateOf<MatchLiveModel?>(null) }
    var events by remember { mutableStateOf(emptyList<MatchEventModel>()) }
    var players by remember { mutableStateOf(emptyList<PlayerModel>()) }
    var editing by remember { mutableStateOf<MatchEventModel?>(null) }
    var message by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(emptyList<MatchLiveModel>()) }
    var selectedExecution by remember { mutableStateOf<String?>(null) }

    DisposableEffect(matchId) {
        val stopMatch = FirebaseMatchManager.observeMatch(
            matchId = matchId,
            onLiveChanged = { live = it },
            onEventsChanged = { events = it },
            onError = { message = "Error de Firebase: $it" },
            academiaId = context.academiaId,
            equipoContextoId = context.equipoId
        )
        val stopPlayers = FirebaseMatchManager.observePlayers(
            matchId = matchId,
            onPlayersChanged = { players = it },
            onError = { message = "Error de Firebase: $it" },
            academiaId = context.academiaId,
            equipoContextoId = context.equipoId
        )
        val stopHistory = FirebaseMatchManager.observeExecutions(
            context, onChanged = { history = it }, onError = { message = "Error de historial: $it" }
        )
        onDispose {
            stopMatch()
            stopPlayers()
            stopHistory()
        }
    }

    val homeTeamId = live?.equipoLocalId ?: "los-cedros"
    val awayTeamId = live?.equipoVisitanteId ?: "deportivo-surco"
    val homeTeamName = live?.equipoLocalNombre ?: "Los Cedros"
    val awayTeamName = live?.equipoVisitanteNombre ?: "Deportivo Surco"
    fun teamName(teamId: String) = when (teamId) {
        homeTeamId -> homeTeamName
        awayTeamId -> awayTeamName
        else -> "Partido"
    }

    val executionId = selectedExecution ?: live?.ejecucionId
    val archived = executionId != live?.ejecucionId
    val visibleEvents = events.filter { !it.anulado && it.ejecucionId == executionId }.asReversed()
    Eyebrow("${homeTeamName.uppercase()} VS. ${awayTeamName.uppercase()}")
    SectionTitle("Eventos registrados", "${visibleEvents.size} eventos")
    Notice("Toca «Editar» para asignar jugador, cambiar minuto, equipo u observaciones. Los cambios se ven al instante en todos los dispositivos.")
    SecondaryAction("Ejecucion actual", onClick = { selectedExecution = null; editing = null })
    history.forEachIndexed { index, execution ->
        SecondaryAction("Historial ${history.size - index} · ${execution.estado} · ${execution.ejecucionId.take(8)}", onClick = {
            selectedExecution = execution.ejecucionId
            editing = null
        })
    }
    if (archived) Notice("Historial conservado: solo lectura. Sus goles no cuentan en la ejecucion actual.")
    message.takeIf(String::isNotBlank)?.let { Notice(it, warning = isMatchError(it)) }
    MockCard {
        if (visibleEvents.isEmpty()) {
            Body("Aún no hay eventos. Se mostrarán aquí en cuanto se registren desde el partido en vivo.")
        }
        visibleEvents.forEachIndexed { index, event ->
            EventLine(
                "${event.minuto}′",
                event.tipo,
                buildString {
                    append(teamName(event.equipoId))
                    append(" · ")
                    append(event.jugadorNombre.ifBlank { "Sin jugador" })
                    if (event.observaciones.isNotBlank()) append(" · ${event.observaciones}")
                    if (event.editadoEn > 0) append(" · Editado")
                }
            )
            if (!archived) SecondaryAction("Editar", onClick = { editing = event })
            if (index < visibleEvents.lastIndex) SoftDivider()
        }
    }

    editing?.let { event ->
        EditEventDialog(
            event = event,
            players = players,
            homeTeamId = homeTeamId,
            homeTeamName = homeTeamName,
            awayTeamId = awayTeamId,
            awayTeamName = awayTeamName,
            onDismiss = { editing = null },
            onSave = { minuto, equipoId, jugadorId, jugadorNombre, observaciones ->
                editing = null
                message = "Guardando cambios…"
                scope.launch {
                    val result = FirebaseMatchManager.actualizarEvento(
                        matchId = matchId,
                        eventoId = event.eventoId,
                        minuto = minuto,
                        equipoId = equipoId,
                        jugadorId = jugadorId,
                        jugadorNombre = jugadorNombre,
                        observaciones = observaciones,
                        academiaId = context.academiaId,
                        equipoContextoId = context.equipoId
                    )
                    message = if (result.isSuccess) "Evento actualizado."
                    else matchActionError("editar eventos", result.exceptionOrNull())
                }
            }
        )
    }
}

@Composable
private fun EditEventDialog(
    event: MatchEventModel,
    players: List<PlayerModel>,
    homeTeamId: String,
    homeTeamName: String,
    awayTeamId: String,
    awayTeamName: String,
    onDismiss: () -> Unit,
    onSave: (minuto: Int, equipoId: String, jugadorId: String, jugadorNombre: String, observaciones: String) -> Unit
) {
    var minuteInput by remember(event.eventoId) { mutableStateOf(event.minuto.toString()) }
    var teamId by remember(event.eventoId) { mutableStateOf(event.equipoId.ifBlank { homeTeamId }) }
    var playerId by remember(event.eventoId) { mutableStateOf(event.jugadorId) }
    var notes by remember(event.eventoId) { mutableStateOf(event.observaciones) }

    val minute = minuteInput.toIntOrNull()
    val minuteValid = minute != null && minute in 0..130
    val teamPlayers = players.filter { it.equipoId == teamId }
    val selectedPlayer = teamPlayers.firstOrNull { it.jugadorId == playerId }
    val preserveOriginal = playerId.isNotBlank() && selectedPlayer == null &&
        playerId == event.jugadorId && teamId == event.equipoId

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar · ${event.tipo}") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = minuteInput,
                    onValueChange = { minuteInput = it.filter(Char::isDigit).take(3) },
                    label = { Text("Minuto") },
                    isError = !minuteValid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Equipo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { teamId = homeTeamId; playerId = "" },
                        enabled = teamId != homeTeamId,
                        modifier = Modifier.weight(1f)
                    ) { Text(homeTeamName) }
                    Button(
                        onClick = { teamId = awayTeamId; playerId = "" },
                        enabled = teamId != awayTeamId,
                        modifier = Modifier.weight(1f)
                    ) { Text(awayTeamName) }
                }
                Text("Jugador", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                PlayerOption("Sin jugador", selected = playerId.isBlank()) { playerId = "" }
                if (preserveOriginal) {
                    PlayerOption("${event.jugadorNombre.ifBlank { "Jugador original" }} · registro anterior",
                        selected = true) { playerId = event.jugadorId }
                }
                teamPlayers.forEach { player ->
                    PlayerOption("#${player.numero} · ${player.nombre}", selected = player.jugadorId == playerId) {
                        playerId = player.jugadorId
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(140) },
                    label = { Text("Observaciones") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = minuteValid,
                onClick = {
                    onSave(
                        minute ?: event.minuto, teamId,
                        selectedPlayer?.jugadorId ?: if (preserveOriginal) event.jugadorId else "",
                        selectedPlayer?.let { "#${it.numero} ${it.nombre}" }
                            ?: if (preserveOriginal) event.jugadorNombre else "",
                        notes.trim()
                    )
                }
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun PlayerOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
