package com.example.sportprog3.presentation.match

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sportprog3.data.remote.MatchContext
import com.example.sportprog3.data.remote.AcademyTeam
import com.example.sportprog3.data.remote.LineupCandidate
import com.example.sportprog3.data.remote.PlayerPositions
import com.example.sportprog3.data.remote.RosterSportsRepository
import com.example.sportprog3.data.remote.MatchScheduleDraft
import com.example.sportprog3.data.remote.MatchScheduleValidation
import com.example.sportprog3.data.remote.MatchSchedulingRepository
import com.example.sportprog3.data.remote.MatchSelection
import com.example.sportprog3.data.remote.ScheduledMatch
import com.example.sportprog3.data.remote.SchedulingAccess
import com.example.sportprog3.data.remote.SchedulingTeam
import com.example.sportprog3.data.remote.SchedulingTeamSelection
import com.example.sportprog3.presentation.components.MockCard
import com.example.sportprog3.presentation.components.Badge
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.Eyebrow
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.ScreenFrame
import com.example.sportprog3.presentation.components.SectionTitle
import com.google.firebase.auth.FirebaseAuth
import com.example.sportprog3.ui.theme.Forest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun UpcomingMatchSelectionView(onMatchSelected: () -> Unit) {
    val repository = remember { MatchSchedulingRepository() }
    var authUid by remember { mutableStateOf(FirebaseAuth.getInstance().currentUser?.uid) }
    var access by remember(authUid) { mutableStateOf<SchedulingAccess?>(null) }
    var pendingMatches by remember(authUid) {
        mutableStateOf<List<Pair<SchedulingTeam, ScheduledMatch>>>(emptyList())
    }
    var busy by remember(authUid) { mutableStateOf(false) }
    var message by remember(authUid) { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    val zone = remember { ZoneId.systemDefault() }

    DisposableEffect(Unit) {
        val auth = FirebaseAuth.getInstance()
        val listener = FirebaseAuth.AuthStateListener { authUid = it.currentUser?.uid }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(authUid, refresh) {
        busy = true
        message = ""
        pendingMatches = emptyList()
        try {
            val currentAccess = repository.loadAccess()
            val teams = repository.loadTeams(currentAccess)
            val matches = teams.flatMap { team ->
                repository.loadMatches(currentAccess, team.id)
                    .filter { it.isPendingStart() || it.isInProgress() }
                    .map { team to it }
            }
            access = currentAccess
            pendingMatches = matches.sortedBy { it.second.fechaMillis }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            access = null
            pendingMatches = emptyList()
            message = e.localizedMessage ?: "No se pudieron cargar los partidos."
        } finally {
            busy = false
        }
    }

    SectionTitle("Seleccionar partido")
    Text("Continúa un partido en curso o selecciona uno pendiente de tus equipos asignados.")
    Text("Antes de iniciar, prepara y confirma la alineación del partido.")
    TextButton(onClick = { refresh++ }, enabled = !busy) {
        Text("Actualizar partidos")
    }
    if (busy) Text("Cargando partidos…")
    if (message.isNotBlank()) Text(message)
    val inProgress = pendingMatches.filter { it.second.isInProgress() }
    val upcoming = pendingMatches.filter { it.second.isPendingStart() }
    listOf("Partidos en curso" to inProgress, "Partidos pendientes de inicio" to upcoming)
        .forEach { (title, matches) ->
        SectionTitle(title)
        if (!busy && message.isBlank() && matches.isEmpty()) {
            Text(if (title == "Partidos en curso") "No hay partidos en curso."
                else "No hay partidos pendientes de inicio.")
        }
        matches.forEach { (team, match) ->
        MockCard {
            Badge(if (match.isInProgress()) "En juego" else "Programado")
            Text("${team.nombre} vs. ${match.rivalNombre}", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, color = Forest)
            Body(Instant.ofEpochMilli(match.fechaMillis).atZone(zone)
                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")))
            Body("${match.ubicacion} · ${if (match.condicion == "LOCAL") "Local" else "Visitante"}")
            access?.takeIf { match.estado == "PROGRAMADO" && match.fase == "SIN_INICIAR" }?.let {
                InitialLineupPreparation(repository, it, team.id, match.id)
            }
            Button(enabled = !busy, onClick = {
                val currentAccess = access ?: return@Button
                MatchSelection.select(MatchContext(currentAccess.academiaId, team.id, match.id))
                onMatchSelected()
            }) {
                Text(if (match.isInProgress()) "Continuar partido" else "Abrir partido para iniciar")
            }
        }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatchScheduleScreen(preferredTeam: AcademyTeam? = null, onOpenMatch: () -> Unit) {
    val repository = remember { MatchSchedulingRepository() }
    val scope = rememberCoroutineScope()
    var authUid by remember { mutableStateOf(FirebaseAuth.getInstance().currentUser?.uid) }
    var access by remember(authUid) { mutableStateOf<SchedulingAccess?>(null) }
    var teams by remember(authUid) { mutableStateOf<List<SchedulingTeam>>(emptyList()) }
    var equipoId by remember(authUid) { mutableStateOf("") }
    var matches by remember(authUid) { mutableStateOf<List<ScheduledMatch>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var saving by remember(authUid) { mutableStateOf(false) }
    var loadingAccess by remember(authUid) { mutableStateOf(false) }
    var loadingMatches by remember(authUid) { mutableStateOf(false) }
    val busy = saving || loadingAccess || loadingMatches
    var message by remember(authUid) { mutableStateOf("") }
    var editing by remember(authUid, equipoId) { mutableStateOf<String?>(null) }
    var rivalId by remember(authUid, equipoId) { mutableStateOf(repository.newRivalId()) }
    var rival by remember(authUid, equipoId) { mutableStateOf("") }
    var condition by remember(authUid, equipoId) { mutableStateOf("LOCAL") }
    var date by remember(authUid, equipoId) { mutableStateOf("") }
    var time by remember(authUid, equipoId) { mutableStateOf("") }
    var field by remember(authUid, equipoId) { mutableStateOf("") }
    var location by remember(authUid, equipoId) { mutableStateOf("") }
    var cancelling by remember(authUid, equipoId) { mutableStateOf<ScheduledMatch?>(null) }
    var showForm by remember(authUid, equipoId) { mutableStateOf(false) }
    val zone = remember { ZoneId.systemDefault() }

    fun clearForm() {
        editing = null
        rivalId = repository.newRivalId()
        rival = ""
        date = ""
        time = ""
        field = ""
        location = ""
        condition = "LOCAL"
        showForm = false
    }

    DisposableEffect(Unit) {
        val auth = FirebaseAuth.getInstance()
        val listener = FirebaseAuth.AuthStateListener { authUid = it.currentUser?.uid }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(authUid, refresh) {
        loadingAccess = true
        message = ""
        matches = emptyList()
        access = null
        try {
            val loaded = repository.loadAccess()
            val loadedTeams = repository.loadTeams(loaded)
            access = loaded
            teams = loadedTeams
            if (loadedTeams.none { it.id == equipoId }) {
                equipoId = SchedulingTeamSelection.initial(loaded.academiaId, loadedTeams, preferredTeam).orEmpty()
                if (preferredTeam != null && equipoId.isEmpty()) {
                    message = "El equipo seleccionado ya no está disponible. Elige otro equipo autorizado."
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            access = null
            teams = emptyList()
            equipoId = ""
            message = e.localizedMessage ?: "No se pudo cargar la academia."
        } finally {
            loadingAccess = false
        }
    }
    LaunchedEffect(access, equipoId, refresh) {
        matches = emptyList()
        val currentAccess = access ?: return@LaunchedEffect
        if (equipoId.isEmpty()) return@LaunchedEffect
        loadingMatches = true
        try {
            matches = repository.loadMatches(currentAccess, equipoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = e.localizedMessage ?: "No se pudieron cargar los partidos."
        } finally {
            loadingMatches = false
        }
    }

    ScreenFrame {
        Eyebrow("GESTIÓN DEPORTIVA", Forest)
        Text("Partidos", style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = Forest)
        Body("Organiza los encuentros y prepara tu equipo.")
        access?.let {
            Body("Academia: ${it.academiaId}")
        }
        if (message.isNotBlank()) Notice(message, warning = true)
        if (busy) Body("Actualizando información…")
        TextButton(onClick = { refresh++ }, enabled = !busy) { Text("Actualizar") }
        SectionTitle("Equipo activo")
        if (!busy && teams.isEmpty() && message.isBlank()) Body("No hay equipos activos autorizados.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            teams.forEach { team ->
                FilterChip(selected = equipoId == team.id, onClick = { equipoId = team.id; message = "" },
                    enabled = !busy, label = { Text(team.nombre) })
            }
        }
        val currentAccess = access
        if (currentAccess?.isAdmin == true && equipoId.isNotBlank()) {
            if (!showForm) Button(onClick = { showForm = true }, enabled = !busy,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Text("＋ Programar partido")
            }
            if (showForm) MockCard {
            SectionTitle(if (editing == null) "Nuevo partido" else "Editar partido")
            Body("Duración: 120 minutos. Inicio cada 30 minutos (:00 o :30), zona ${zone.id}.")
            val registeredRivals = teams.filter { it.id != equipoId }
            Text("Equipo rival (selecciona un equipo registrado)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            if (registeredRivals.isEmpty()) {
                Notice("No hay otros equipos registrados en esta academia para seleccionar como rival. Registra un equipo rival en 'Gestionar equipos' primero.", warning = true)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    registeredRivals.forEach { teamOption ->
                        FilterChip(
                            selected = rival == teamOption.nombre,
                            onClick = {
                                rival = teamOption.nombre
                                rivalId = if (teamOption.id.startsWith("externo-")) teamOption.id else "externo-" + teamOption.id.replace(Regex("[^a-zA-Z0-9_-]"), "-")
                            },
                            enabled = !busy,
                            label = { Text(teamOption.nombre) }
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterChip(selected = condition == "LOCAL", onClick = { condition = "LOCAL" },
                    enabled = !busy, label = { Text("Local") })
                FilterChip(selected = condition == "VISITANTE", onClick = { condition = "VISITANTE" },
                    enabled = !busy, label = { Text("Visitante") })
            }
            ScheduleDateTime(date, time, !busy, onDateChange = { date = it }, onTimeChange = { time = it })
            ScheduleField("ID compartido de cancha (ej. cancha-1)", field, !busy) { field = it }
            Body("Usa el mismo identificador para reservar la misma cancha en toda la academia.")
            ScheduleField("Ubicación / nombre de cancha", location, !busy) { location = it }
            Button(enabled = !busy && rival.isNotBlank() && registeredRivals.isNotEmpty(), onClick = {
                saving = true
                message = ""
                scope.launch {
                    try {
                        val draft = MatchScheduleDraft(rivalId, rival, condition,
                            MatchScheduleValidation.parseDateTime(date, time, zone), field, location)
                        repository.save(currentAccess, equipoId, draft, editing)
                        clearForm()
                        refresh++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        message = e.localizedMessage ?: "No se pudo guardar el partido."
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (editing == null) "Crear partido programado" else "Guardar cambios") }
            TextButton(onClick = { clearForm() }, enabled = !busy) {
                Text(if (editing != null) "Descartar edición" else "Cerrar")
            }
            }
        }
        SectionTitle("Partidos del equipo")
        Body("Prepara la alineación antes de iniciar el encuentro.")
        if (!busy && equipoId.isNotBlank() && matches.isEmpty()) Body("No hay partidos registrados.")
        matches.forEach { match ->
            MockCard {
                Badge(match.estado.replace('_', ' '))
                Text("vs. ${match.rivalNombre}", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = Forest)
                Body(Instant.ofEpochMilli(match.fechaMillis).atZone(zone)
                    .format(DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")))
                Body("${match.ubicacion} · ${if (match.condicion == "LOCAL") "Local" else "Visitante"}")
                if (access != null && match.estado == "PROGRAMADO") {
                    InitialLineupPreparation(repository, access!!, equipoId, match.id)
                }
                if (access?.isAdmin == false) {
                    Button(enabled = !busy && match.estado != "CANCELADO", onClick = {
                        val a = access ?: return@Button
                        MatchSelection.select(MatchContext(a.academiaId, equipoId, match.id))
                        onOpenMatch()
                    }) { Text("Seleccionar y abrir partido") }
                }
                if (access?.isAdmin == true && match.estado == "PROGRAMADO") {
                    if (!match.rivalId.startsWith("externo-")) {
                        Text("Este partido tiene un rival interno o heredado. Su edición aún no está disponible; no se cambiará su identidad.")
                    }
                    TextButton(enabled = !busy && match.rivalId.startsWith("externo-"), onClick = {
                        editing = match.id
                        showForm = true
                        rivalId = match.rivalId
                        rival = match.rivalNombre
                        condition = match.condicion
                        val local = Instant.ofEpochMilli(match.fechaMillis).atZone(zone)
                        date = local.format(DateTimeFormatter.ISO_LOCAL_DATE)
                        time = local.format(DateTimeFormatter.ofPattern("HH:mm"))
                        field = match.canchaId
                        location = match.ubicacion
                    }) { Text("Editar / reprogramar") }
                    TextButton(enabled = !busy, onClick = { cancelling = match }) { Text("Cancelar partido") }
                }
            }
        }
    }
    cancelling?.let { match ->
        AlertDialog(
            onDismissRequest = { if (!busy) cancelling = null },
            title = { Text("¿Cancelar partido?") },
            text = { Text("Se liberarán las reservas. El partido y sus referencias se conservarán como CANCELADO.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val a = access ?: return@TextButton
                    saving = true
                    scope.launch {
                        try {
                            repository.cancel(a, equipoId, match.id)
                            if (editing == match.id) clearForm()
                            cancelling = null
                            refresh++
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            message = e.localizedMessage ?: "No se pudo cancelar."
                            cancelling = null
                        } finally {
                            saving = false
                        }
                    }
                }) { Text("Confirmar cancelación") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { cancelling = null }) { Text("Volver") } }
        )
    }
}

@Composable
private fun ScheduleDateTime(
    date: String,
    time: String,
    enabled: Boolean,
    onDateChange: (String) -> Unit,
    onTimeChange: (String) -> Unit
) {
    val context = LocalContext.current
    ScheduleField("Fecha (yyyy-MM-dd)", date, enabled, onDateChange)
    OutlinedButton(enabled = enabled, onClick = {
        val initial = runCatching { LocalDate.parse(date) }.getOrElse { LocalDate.now() }
        DatePickerDialog(context, { _, year, month, day ->
            onDateChange(LocalDate.of(year, month + 1, day).toString())
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
    }) { Text("Elegir fecha") }
    ScheduleField("Hora (HH:mm)", time, enabled, onTimeChange)
    OutlinedButton(enabled = enabled, onClick = {
        val initial = runCatching { LocalTime.parse(time) }.getOrElse { LocalTime.now() }
        TimePickerDialog(context, { _, hour, minute ->
            onTimeChange(String.format(Locale.ROOT, "%02d:%02d", hour, minute))
        }, initial.hour, initial.minute, true).show()
    }) { Text("Elegir hora") }
}

@Composable
private fun ScheduleField(label: String, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) },
        enabled = enabled, singleLine = true, shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InitialLineupPreparation(
    repository: MatchSchedulingRepository, access: SchedulingAccess, equipoId: String, partidoId: String
) {
    val scope = rememberCoroutineScope()
    var players by remember(partidoId, equipoId, access.uid) { mutableStateOf<List<LineupCandidate>>(emptyList()) }
    var expanded by remember(partidoId, equipoId, access.uid) { mutableStateOf(false) }
    var busy by remember(partidoId, equipoId, access.uid) { mutableStateOf(false) }
    var message by remember(partidoId, equipoId, access.uid) { mutableStateOf("") }
    var warning by remember(partidoId, equipoId, access.uid) { mutableStateOf("") }
    var search by remember(partidoId, equipoId, access.uid) { mutableStateOf("") }
    var page by remember(partidoId, equipoId, access.uid) { mutableIntStateOf(0) }
    var editingPlayer by remember(partidoId, equipoId, access.uid) { mutableStateOf<LineupCandidate?>(null) }
    var position by remember(partidoId, equipoId, access.uid) { mutableStateOf("") }
    TextButton(enabled = !busy, onClick = {
        expanded = !expanded
        if (expanded) {
            busy = true
            message = ""
            scope.launch {
                try {
                    val preparation = repository.loadPreparation(access, equipoId, partidoId)
                    players = preparation.players
                    warning = when {
                        preparation.unavailablePlayerIds.isNotEmpty() ->
                            "Hay jugadores de la alineación guardada que ya no tienen membresía activa: " +
                                preparation.unavailablePlayerIds.joinToString() +
                                ". Revisa y confirma la alineación nuevamente."
                        preparation.previousExecution ->
                            "La alineación pertenece a una ejecución anterior. Selecciona y confirma los jugadores para esta ejecución."
                        else -> ""
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    players = emptyList()
                    message = e.localizedMessage ?: "No se pudo cargar el plantel real."
                } finally {
                    busy = false
                }
            }
        }
    }) { Text(if (expanded) "Ocultar alineación" else "Elegir alineación") }
    if (expanded) {
        SectionTitle("Tu alineación", "${players.count { it.selected }} / 16")
        Body("${players.count { it.selected && it.titular }} titulares · " +
            "${players.count { it.selected && !it.titular }} suplentes")
        Body("Dorsales guardados por equipo. Posición inicial: Mediocampo si aún no estaba definida.")
        if (warning.isNotBlank()) Notice(warning, warning = true)
        if (!busy && players.isEmpty() && message.isBlank()) Text("No hay jugadores activos disponibles. " +
            "Solicita su incorporación desde el plantel.")
        OutlinedTextField(value = search, onValueChange = { search = it; page = 0 },
            label = { Text("Buscar jugador o dorsal") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        val filtered = players.filter { search.isBlank() ||
            it.nombre.contains(search.trim(), ignoreCase = true) || it.numero == search.trim() }
            .sortedBy { it.numero.toIntOrNull() ?: Int.MAX_VALUE }
        val pages = ((filtered.size + 5) / 6).coerceAtLeast(1)
        filtered.drop(page.coerceAtMost(pages - 1) * 6).take(6).forEach { player ->
            MockCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(checked = player.selected, enabled = !busy && (player.selected || players.count { it.selected } < 16),
                        onCheckedChange = { selected ->
                            val starter = player.titular && players.count { it.selected && it.titular } < 11
                            players = players.map { if (it.jugadorId == player.jugadorId)
                                it.copy(selected = selected, titular = if (selected) starter else it.titular) else it }
                        })
                    Text("#${player.numero} · ${player.nombre}", fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = !busy, onClick = { editingPlayer = player; position = player.posicion }) {
                        Text("${player.posicion} · editar")
                    }
                    if (player.selected) TextButton(
                        enabled = !busy && (player.titular || players.count { it.selected && it.titular } < 11), onClick = {
                        players = players.map { if (it.jugadorId == player.jugadorId) it.copy(titular = !it.titular) else it }
                    }) { Text(if (player.titular) "Titular" else "Suplente") }
                }
            }
        }
        if (filtered.isEmpty() && players.isNotEmpty()) Body("No hay coincidencias.")
        if (pages > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = page > 0, onClick = { page-- }) { Text("Anterior") }
            Text("${page + 1} / $pages")
            TextButton(enabled = page < pages - 1, onClick = { page++ }) { Text("Siguiente") }
        }
        Button(enabled = !busy && players.any { it.selected }, onClick = {
            val selected = players.filter { it.selected }
            busy = true
            message = ""
            scope.launch {
                try {
                    repository.confirmInitialLineup(access, equipoId, partidoId, selected)
                    warning = ""
                    message = "Alineación inicial confirmada con ${selected.count { it.titular }} titulares " +
                        "y ${selected.count { !it.titular }} suplentes. Ya puedes abrir el partido."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.localizedMessage ?: "No se pudo confirmar la alineación."
                } finally {
                    busy = false
                }
            }
        }) { Text("Confirmar alineación inicial") }
        if (busy) Text("Cargando / guardando alineación…")
        if (message.isNotBlank()) Text(message)
    }
    editingPlayer?.let { player ->
        AlertDialog(onDismissRequest = { if (!busy) editingPlayer = null },
            title = { Text("#${player.numero} · ${player.nombre}") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerPositions.values.forEach { value ->
                        FilterChip(selected = position == value, enabled = !busy,
                            onClick = { position = value }, label = { Text(value) })
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            RosterSportsRepository().savePosition(access.academiaId, equipoId, player.membershipId, position)
                            players = players.map { if (it.jugadorId == player.jugadorId) it.copy(posicion = position) else it }
                            editingPlayer = null
                            message = "Posición guardada en el plantel."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            message = e.localizedMessage ?: "No se pudo guardar la posición."
                            editingPlayer = null
                        } finally { busy = false }
                    }
                }) { Text(if (busy) "Guardando…" else "Guardar posición") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { editingPlayer = null }) { Text("Cancelar") } })
    }
}
