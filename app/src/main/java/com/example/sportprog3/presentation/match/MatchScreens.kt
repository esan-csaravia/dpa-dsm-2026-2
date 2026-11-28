package com.example.sportprog3.presentation.match

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.sportprog3.data.model.MatchEventModel
import com.example.sportprog3.data.model.MatchLiveModel
import com.example.sportprog3.data.model.PlayerModel
import com.example.sportprog3.data.model.isGoalFor
import com.example.sportprog3.data.remote.ConvocatoriaModel
import com.example.sportprog3.data.remote.ConvocatoriaSeleccionItem
import com.example.sportprog3.data.remote.FirebaseMatchManager
import com.example.sportprog3.data.remote.MatchContext
import com.example.sportprog3.data.remote.MatchSelection
import com.example.sportprog3.data.remote.PlayerStatsModel
import com.example.sportprog3.data.remote.TeamStatsModel
import com.example.sportprog3.presentation.components.Badge
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.Eyebrow
import com.example.sportprog3.presentation.components.EventLine
import com.example.sportprog3.presentation.components.Metric
import com.example.sportprog3.presentation.components.MockCard
import com.example.sportprog3.presentation.components.MockField
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.PlayerRow
import com.example.sportprog3.presentation.components.PrimaryAction
import com.example.sportprog3.presentation.components.ScreenFrame
import com.example.sportprog3.presentation.components.SectionTitle
import com.example.sportprog3.presentation.components.SecondaryAction
import com.example.sportprog3.presentation.components.SoftDivider
import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.ForestDeep
import com.example.sportprog3.ui.theme.Lime
import com.example.sportprog3.ui.theme.Muted
import com.example.sportprog3.ui.theme.Rose
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MatchScreens(
    screen: Int,
    onNavigate: (Int) -> Unit = {},
    showUpcomingMatches: Boolean = false,
    onMatchSelected: () -> Unit = {}
) {
    val context by MatchSelection.current.collectAsState()
    key(context) {
      ScreenFrame {
        when (screen) {
            10 -> CallupView(onNavigate)
            12 -> if (showUpcomingMatches) {
                UpcomingMatchSelectionView(onMatchSelected)
            } else {
                LiveOperatorView(context, onNavigate)
            }
            13 -> EventFormView(context, onNavigate)
            14 -> LiveEventsView(context)
            15 -> StatsView()
            16 -> MatchSummaryView()
            21 -> EventCatalogView()
        }
      }
    }
}

@Composable
private fun CallupView(onNavigate: (Int) -> Unit) {
    val context by MatchSelection.current.collectAsState()
    val scope = rememberCoroutineScope()
    var matchLive by remember { mutableStateOf<MatchLiveModel?>(null) }
    var convocatoria by remember { mutableStateOf<ConvocatoriaModel?>(null) }
    var activeMembers by remember { mutableStateOf(emptyList<ConvocatoriaSeleccionItem>()) }
    var selectedPlayerIds by remember { mutableStateOf(setOf<String>()) }
    var citacionText by remember { mutableStateOf("14:30 hrs - Cancha 1") }
    var limiteText by remember { mutableStateOf("Sábado 18:00 hrs") }
    var notasText by remember { mutableStateOf("Asistir con indumentaria oficial") }
    var statusFilter by remember { mutableStateOf("TODOS") }
    var message by remember { mutableStateOf("Cargando datos de Firestore…") }
    var saving by remember { mutableStateOf(false) }
    var customComment by remember { mutableStateOf("") }
    var responseModalPlayer by remember { mutableStateOf<ConvocatoriaSeleccionItem?>(null) }

    DisposableEffect(context) {
        val stopMatch = FirebaseMatchManager.observeMatch(
            matchId = context.partidoId,
            onLiveChanged = { matchLive = it },
            onEventsChanged = {},
            onError = { message = "Error partido: $it" },
            academiaId = context.academiaId,
            equipoContextoId = context.equipoId
        )
        val stopConvocatoria = FirebaseMatchManager.observeConvocatoria(
            academiaId = context.academiaId,
            equipoId = context.equipoId,
            partidoId = context.partidoId,
            onConvocatoriaChanged = { conv ->
                convocatoria = conv
                if (conv != null) {
                    citacionText = conv.citacionEnTexto.ifBlank { citacionText }
                    limiteText = conv.limiteRespuestaEnTexto.ifBlank { limiteText }
                    notasText = conv.notas.ifBlank { notasText }
                    selectedPlayerIds = conv.seleccion.map { it.jugadorId }.toSet()
                }
                if (message == "Cargando datos de Firestore…") message = ""
            },
            onError = { message = "Error convocatoria: $it" }
        )
        val stopMembers = FirebaseMatchManager.observeActiveMembers(
            academiaId = context.academiaId,
            equipoId = context.equipoId,
            onMembersChanged = { members ->
                activeMembers = members
                if (convocatoria == null) {
                    selectedPlayerIds = members.map { it.jugadorId }.toSet()
                }
            },
            onError = { message = "Error plantel: $it" }
        )
        onDispose {
            stopMatch()
            stopConvocatoria()
            stopMembers()
        }
    }

    val rivalName = matchLive?.equipoVisitanteNombre?.takeIf { matchLive?.equipoLocalId == context.equipoId }
        ?: matchLive?.equipoLocalNombre
        ?: "Rival programado"

    val currentCallupItems = remember(activeMembers, convocatoria, selectedPlayerIds) {
        if (convocatoria != null && convocatoria!!.seleccion.isNotEmpty()) {
            val mapSaved = convocatoria!!.seleccion.associateBy { it.jugadorId }
            activeMembers.map { member ->
                val saved = mapSaved[member.jugadorId]
                if (saved != null) {
                    member.copy(
                        estado = saved.estado,
                        comentario = saved.comentario,
                        nombre = saved.nombre.ifBlank { member.nombre },
                        dorsal = if (saved.dorsal > 0) saved.dorsal else member.dorsal,
                        posicion = saved.posicion.ifBlank { member.posicion }
                    )
                } else member
            }
        } else activeMembers
    }

    val convenedItems = currentCallupItems.filter { it.jugadorId in selectedPlayerIds }
    val totalConvocados = convenedItems.size
    val totalConfirmados = convenedItems.count { it.estado.equals("Confirmado", ignoreCase = true) }
    val totalRechazados = convenedItems.count { it.estado.equals("Rechazado", ignoreCase = true) || it.estado.equals("No disponible", ignoreCase = true) }

    val filteredList = convenedItems.filter { item ->
        when (statusFilter) {
            "CONFIRMADOS" -> item.estado.equals("Confirmado", ignoreCase = true)
            "RECHAZADOS" -> item.estado.equals("Rechazado", ignoreCase = true) || item.estado.equals("No disponible", ignoreCase = true)
            "PENDIENTES" -> !item.estado.equals("Confirmado", ignoreCase = true) && !item.estado.equals("Rechazado", ignoreCase = true) && !item.estado.equals("No disponible", ignoreCase = true)
            else -> true
        }
    }

    Eyebrow("CONVOCATORIA DE PARTIDO")
    SectionTitle("Citación de Plantel", rivalName)
    SecondaryAction("Seleccionar otro partido", onClick = { onNavigate(36) })

    MockCard(containerColor = ForestDeep) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Eyebrow("PARTIDO PRÓXIMO", Lime)
            Badge(
                text = convocatoria?.estado ?: "SIN PUBLICAR",
                color = if (convocatoria?.estado == "ABIERTA") Lime else Rose
            )
        }
        Text(
            text = "vs. $rivalName",
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Body("Cancha principal · Citación: $citacionText", Color.White.copy(alpha = .8f))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Metric("$totalConvocados", "convocados", valueColor = Color.White, labelColor = Color.White.copy(alpha = .75f))
            Metric("$totalConfirmados", "confirmados", valueColor = Lime, labelColor = Color.White.copy(alpha = .75f))
            Metric("$totalRechazados", "bajas", valueColor = Rose, labelColor = Color.White.copy(alpha = .75f))
        }
    }

    if (message.isNotBlank()) {
        Body(message, if (message.startsWith("Error")) Rose else Forest)
    }

    SectionTitle("Configuración de Citación", "Cuerpo Técnico")
    MockCard {
        OutlinedTextField(
            value = citacionText,
            onValueChange = { citacionText = it },
            label = { Text("Hora / Lugar de citación") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = limiteText,
            onValueChange = { limiteText = it },
            label = { Text("Límite de respuesta") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = notasText,
            onValueChange = { notasText = it },
            label = { Text("Notas o indicaciones especiales") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { selectedPlayerIds = activeMembers.map { it.jugadorId }.toSet() },
                modifier = Modifier.weight(1f)
            ) { Text("Seleccionar todos (${activeMembers.size})") }
            OutlinedButton(
                onClick = { selectedPlayerIds = emptySet() },
                modifier = Modifier.weight(1f)
            ) { Text("Deseleccionar") }
        }

        Button(
            onClick = {
                if (saving) return@Button
                saving = true
                message = "Guardando convocatoria en Firestore…"
                scope.launch {
                    val selectionToSave = activeMembers.filter { it.jugadorId in selectedPlayerIds }.map { member ->
                        val existing = currentCallupItems.firstOrNull { it.jugadorId == member.jugadorId }
                        member.copy(
                            estado = existing?.estado ?: "Pendiente",
                            comentario = existing?.comentario.orEmpty()
                        )
                    }
                    val model = ConvocatoriaModel(
                        academiaId = context.academiaId,
                        equipoId = context.equipoId,
                        partidoId = context.partidoId,
                        rival = rivalName,
                        ubicacion = "Cancha Sintética",
                        citacionEnTexto = citacionText.trim(),
                        limiteRespuestaEnTexto = limiteText.trim(),
                        estado = "ABIERTA",
                        notas = notasText.trim(),
                        seleccion = selectionToSave
                    )
                    val res = FirebaseMatchManager.guardarConvocatoria(
                        context.academiaId, context.equipoId, context.partidoId, model
                    )
                    saving = false
                    message = if (res.isSuccess) "Convocatoria publicada exitosamente."
                    else "Error al guardar: ${res.exceptionOrNull()?.message}"
                }
            },
            enabled = !saving && selectedPlayerIds.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (saving) "Publicando…" else "Publicar / Actualizar Convocatoria")
        }
    }

    SectionTitle("Jugadores Convocados (${convenedItems.size})", "Estado de Disponibilidad")

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("TODOS", "CONFIRMADOS", "PENDIENTES", "RECHAZADOS").forEach { cat ->
            FilterChip(
                selected = statusFilter == cat,
                onClick = { statusFilter = cat },
                label = { Text(cat) }
            )
        }
    }

    MockCard {
        if (filteredList.isEmpty()) {
            Body("No hay jugadores en este filtro de disponibilidad.")
        }
        filteredList.forEachIndexed { index, player ->
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Checkbox(
                            checked = player.jugadorId in selectedPlayerIds,
                            onCheckedChange = { checked ->
                                selectedPlayerIds = if (checked) selectedPlayerIds + player.jugadorId else selectedPlayerIds - player.jugadorId
                            }
                        )
                        Column {
                            Text(
                                text = "#${if (player.dorsal > 0) player.dorsal else "—"} ${player.nombre}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${player.posicion} · ${player.estado}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted
                            )
                            if (player.comentario.isNotBlank()) {
                                Text(
                                    text = "«${player.comentario}»",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Forest
                                )
                            }
                        }
                    }

                    Badge(
                        text = player.estado,
                        color = when (player.estado) {
                            "Confirmado" -> Lime
                            "Rechazado", "No disponible" -> Rose
                            else -> Color(0xFFFFC107)
                        }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 48.dp, top = 4.dp)
                ) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                message = "Actualizando disponibilidad…"
                                val res = FirebaseMatchManager.responderConvocatoria(
                                    context.academiaId, context.equipoId, context.partidoId,
                                    player.jugadorId, "Confirmado", "Asistiré puntualmente"
                                )
                                message = if (res.isSuccess) "Asistencia confirmada para ${player.nombre}." else "Error: ${res.exceptionOrNull()?.message}"
                            }
                        }
                    ) { Text("Confirmar") }

                    TextButton(
                        onClick = {
                            responseModalPlayer = player
                            customComment = player.comentario
                        }
                    ) { Text("Responder con detalle") }
                }

                if (index < filteredList.lastIndex) SoftDivider()
            }
        }
    }

    if (responseModalPlayer != null) {
        val targetPlayer = responseModalPlayer!!
        AlertDialog(
            onDismissRequest = { responseModalPlayer = null },
            title = { Text("Responder convocatoria - ${targetPlayer.nombre}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Selecciona tu disponibilidad para este partido:")
                    OutlinedTextField(
                        value = customComment,
                        onValueChange = { customComment = it },
                        label = { Text("Motivo / Comentario (opcional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val p = targetPlayer
                        responseModalPlayer = null
                        scope.launch {
                            message = "Enviando respuesta…"
                            val res = FirebaseMatchManager.responderConvocatoria(
                                context.academiaId, context.equipoId, context.partidoId,
                                p.jugadorId, "Confirmado", customComment.trim()
                            )
                            message = if (res.isSuccess) "Respuesta guardada." else "Error: ${res.exceptionOrNull()?.message}"
                        }
                    }
                ) { Text("Confirmar asistencia") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        val p = targetPlayer
                        responseModalPlayer = null
                        scope.launch {
                            message = "Enviando baja…"
                            val res = FirebaseMatchManager.responderConvocatoria(
                                context.academiaId, context.equipoId, context.partidoId,
                                p.jugadorId, "No disponible", customComment.trim()
                            )
                            message = if (res.isSuccess) "Baja registrada." else "Error: ${res.exceptionOrNull()?.message}"
                        }
                    }
                ) { Text("Marcar No disponible") }
            }
        )
    }
}

@Composable
private fun LiveOperatorView(context: MatchContext, onNavigate: (Int) -> Unit) {
    val matchId = context.partidoId
    val scope = rememberCoroutineScope()
    var live by remember { mutableStateOf<MatchLiveModel?>(null) }
    var events by remember { mutableStateOf(emptyList<MatchEventModel>()) }
    var selectedTeamId by remember { mutableStateOf("") }
    var minuteInput by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Conectando con Cloud Firestore…") }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    var canOperate by remember { mutableStateOf(false) }
    var checkingPermission by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(0L) }
    var confirmRestart by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val stopPermission = FirebaseMatchManager.observeOperatorPermission(
            academiaId = context.academiaId,
            equipoId = context.equipoId,
            onChanged = { allowed, error ->
                canOperate = allowed
                permissionMessage = error
                checkingPermission = false
            }
        )
        val stopObserving = FirebaseMatchManager.observeMatch(
            matchId = matchId,
            onLiveChanged = {
                live = it
                if (it != null && (message == "Conectando con Cloud Firestore…" || message.startsWith("Error de carga:"))) message = ""
            },
            onEventsChanged = { events = it },
            onError = { message = "Error de carga: $it" },
            academiaId = context.academiaId,
            equipoContextoId = context.equipoId
        )
        onDispose {
            stopPermission()
            stopObserving()
        }
    }

    val homeTeamId = live?.equipoLocalId.orEmpty()
    val awayTeamId = live?.equipoVisitanteId.orEmpty()
    val homeTeamName = live?.equipoLocalNombre ?: "Cargando equipo local"
    val awayTeamName = live?.equipoVisitanteNombre ?: "Cargando equipo visitante"
    LaunchedEffect(live?.equipoLocalId, live?.equipoVisitanteId) {
        if (selectedTeamId !in listOf(homeTeamId, awayTeamId)) selectedTeamId = homeTeamId
    }
    val currentEvents = events.filter { it.ejecucionId == live?.ejecucionId }
    val execution = live?.ejecucionId.orEmpty()
    val homeScore = events.count { it.isGoalFor(execution, homeTeamId) }
    val awayScore = events.count { it.isGoalFor(execution, awayTeamId) }
    val isLive = live?.estado in listOf("EN_VIVO", "PROGRAMADO", "PRIMER_TIEMPO", "ENTRETIEMPO", "SEGUNDO_TIEMPO")
    val phase = live?.fase ?: "SIN_INICIAR"
    val clockRunning = isLive && (phase == "PRIMER_TIEMPO" || phase == "SEGUNDO_TIEMPO")

    LaunchedEffect(clockRunning, live?.relojInicioEn) {
        while (clockRunning) {
            now = FirebaseMatchManager.deviceNow()
            delay(250)
        }
    }
    fun elapsedMs(at: Long): Long {
        val current = live ?: return 0L
        return current.relojBaseMs + if (clockRunning) (at - current.relojInicioEn).coerceAtLeast(0L) else 0L
    }
    val elapsed = elapsedMs(now)
    val clockMinute = (elapsed / 60_000).toInt()
    val clockText = "%02d:%02d".format(clockMinute, (elapsed / 1000 % 60).toInt())

    val typedMinute = minuteInput.toIntOrNull()
    val minuteValid = minuteInput.isBlank() || (typedMinute != null && typedMinute in 0..130)
    val effectiveMinute = if (minuteInput.isBlank()) clockMinute else typedMinute ?: clockMinute
    val canRegister = canOperate && clockRunning && minuteValid && !saving
    val canStartHalf = canOperate && isLive && !saving && (phase == "SIN_INICIAR" || phase == "ENTRETIEMPO")

    fun changePhase(
        newPhase: String, period: Int, baseMs: Long, type: String, doneMessage: String,
        action: String, finish: Boolean = false, hint: String = ""
    ) {
        saving = true
        message = "Sincronizando…"
        scope.launch {
            val result = FirebaseMatchManager.cambiarFase(
                matchId, newPhase, period, baseMs, type, finish,
                context.academiaId, context.equipoId, live?.ejecucionId ?: "inicial"
            )
            saving = false
            message = if (result.isSuccess) doneMessage
            else matchActionError(action, result.exceptionOrNull(), hint)
        }
    }

    SecondaryAction("Seleccionar / programar partido", onClick = { onNavigate(36) })
    if (checkingPermission) {
        Notice("Verificando permisos del usuario…")
    } else if (!canOperate) {
        Notice(permissionMessage ?: COACH_ONLY_NOTICE, warning = true)
    } else {
        Notice("Permiso de operación confirmado para esta academia.")
    }
    message.takeIf(String::isNotBlank)?.let { Notice(it, warning = isMatchError(it)) }
    MockCard(containerColor = ForestDeep) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Eyebrow(
                when {
                    !isLive -> "ESTADO DEL PARTIDO"
                    phase == "SIN_INICIAR" -> "PARTIDO POR INICIAR"
                    phase == "ENTRETIEMPO" -> "ENTRETIEMPO"
                    else -> "PARTIDO EN CURSO"
                },
                Lime
            )
            Badge(if (isLive) "● EN VIVO" else live?.estado?.replace("_", " ") ?: "CARGANDO", color = Lime)
        }
        Text(
            "$homeTeamName  $homeScore — $awayScore  $awayTeamName",
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black
        )
        Text(clockText, color = Lime, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
        Body(
            when {
                live == null -> "Cargando partido. Revisa la conexion y los permisos."
                live?.estado == "CANCELADO" -> "Partido cancelado"
                !isLive -> "Partido finalizado"
                phase == "SIN_INICIAR" -> "Pulsa «Iniciar partido» para arrancar el reloj"
                phase == "PRIMER_TIEMPO" -> "1.er tiempo · reloj en marcha"
                phase == "ENTRETIEMPO" -> "Reloj detenido · listo para el 2.º tiempo"
                else -> "2.º tiempo · reloj en marcha"
            },
            Color.White.copy(alpha = .8f)
        )
    }
    SectionTitle("Registrar evento rápido", "Cloud Firestore")
    MockCard {
        OutlinedTextField(
            value = minuteInput,
            onValueChange = { input -> minuteInput = input.filter(Char::isDigit).take(3) },
            label = { Text("Minuto del partido") },
            supportingText = {
                Text(
                    if (minuteInput.isBlank()) "Vacío: se usa el minuto del reloj (${clockMinute}′)"
                    else if (minuteValid) "Se usará el minuto ${effectiveMinute}′"
                    else "Ingresa un minuto entre 0 y 130"
                )
            },
            isError = !minuteValid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { selectedTeamId = homeTeamId },
                enabled = selectedTeamId != homeTeamId,
                modifier = Modifier.weight(1f)
            ) { Text(homeTeamName) }
            Button(
                onClick = { selectedTeamId = awayTeamId },
                enabled = selectedTeamId != awayTeamId,
                modifier = Modifier.weight(1f)
            ) { Text(awayTeamName) }
        }
    }
    PrimaryAction(
        text = when (phase) {
            "ENTRETIEMPO" -> "Iniciar 2PT"
            "SEGUNDO_TIEMPO" -> "2PT en juego"
            "PRIMER_TIEMPO" -> "Partido iniciado"
            else -> "Iniciar partido"
        },
        enabled = canStartHalf,
        onClick = {
            if (phase == "ENTRETIEMPO") {
                changePhase(
                    "SEGUNDO_TIEMPO", 2, FirebaseMatchManager.MINUTOS_POR_TIEMPO * 60_000L,
                    "Inicio 2PT", "Segundo tiempo iniciado.", "iniciar el segundo tiempo"
                )
            } else {
                changePhase(
                    "PRIMER_TIEMPO", 1, 0L, "Inicio", "Partido iniciado.", "iniciar el partido",
                    hint = "Si ya eres el Entrenador asignado, confirma antes la alineación inicial en US-036."
                )
            }
        }
    )
    PrimaryAction(
        text = "Finalizar 1PT",
        enabled = canOperate && isLive && !saving && phase == "PRIMER_TIEMPO",
        onClick = {
            changePhase(
                "ENTRETIEMPO", 1, elapsedMs(FirebaseMatchManager.deviceNow()),
                "Fin 1PT", "Primer tiempo finalizado.", "finalizar el primer tiempo"
            )
        }
    )
    val actions = listOf(
        "Gol", "Tarjeta", "Falta", "Penal", "Cambio",
        "Tiro de esquina", "Fuera de juego", "Saque lateral", "Saque de meta"
    )
    actions.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { label ->
                Button(
                    onClick = {
                        val minute = if (minuteInput.isBlank()) {
                            (elapsedMs(FirebaseMatchManager.deviceNow()) / 60_000).toInt()
                        } else effectiveMinute
                        saving = true
                        message = "Registrando $label…"
                        scope.launch {
                            val result = FirebaseMatchManager.registerEvent(
                                matchId = matchId,
                                tipo = label,
                                minuto = minute,
                                periodo = live?.periodo ?: 1,
                                equipoId = selectedTeamId,
                                academiaId = context.academiaId,
                                equipoContextoId = context.equipoId,
                                ejecucionId = live?.ejecucionId ?: "inicial"
                            )
                            saving = false
                            message = if (result.isSuccess) "$label registrado en el minuto $minute′."
                            else matchActionError("registrar eventos", result.exceptionOrNull())
                        }
                    },
                    enabled = canRegister,
                    modifier = Modifier.weight(1f)
                ) { Text(label) }
            }
        }
    }
    SectionTitle("Cronología en vivo")
    MockCard {
        val activeEvents = currentEvents.filterNot { it.anulado }.asReversed().take(8)
        if (activeEvents.isEmpty()) {
            Body("Los eventos nuevos aparecerán aquí para todos los dispositivos conectados.")
        } else {
            activeEvents.forEachIndexed { index, event ->
                val teamName = when (event.equipoId) {
                    homeTeamId -> homeTeamName
                    awayTeamId -> awayTeamName
                    else -> "Partido"
                }
                EventLine(
                    "${event.minuto}′",
                    event.tipo,
                    "$teamName · ${event.jugadorNombre.ifBlank { "Sin jugador" }}"
                )
                if (index < activeEvents.lastIndex) SoftDivider()
            }
        }
    }
    SecondaryAction("Registrar evento con detalle", onClick = { onNavigate(13) })
    SecondaryAction("Ver y editar todos los eventos  →", onClick = { onNavigate(14) })
    PrimaryAction(
        text = if (isLive) "Finalizar partido" else "Partido finalizado",
        enabled = canOperate && isLive && !saving && phase == "SEGUNDO_TIEMPO",
        onClick = {
            changePhase(
                "FINALIZADO", live?.periodo ?: 2, elapsedMs(FirebaseMatchManager.deviceNow()),
                "Fin del partido", "Partido finalizado.", "finalizar el partido", finish = true
            )
        }
    )
    PrimaryAction(
        text = "Reiniciar partido",
        enabled = canOperate && live != null && live?.estado != "CANCELADO" && !saving,
        onClick = { confirmRestart = true }
    )
    if (confirmRestart) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text("Reiniciar partido") },
            text = { Text("Se conservaran la ejecucion y todos sus eventos en el historial. La nueva ejecucion comenzara con marcador 0-0 y reloj 00:00. No se borran jugadores ni alineacion.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestart = false
                    saving = true
                    scope.launch {
                        val result = FirebaseMatchManager.reiniciarPartido(
                            matchId, live?.ejecucionId ?: "inicial", context.academiaId, context.equipoId
                        )
                        saving = false
                        minuteInput = ""
                        message = if (result.isSuccess) "Partido reiniciado. Confirma la alineación de la nueva ejecución antes de iniciarlo."
                        else matchActionError("reiniciar el partido", result.exceptionOrNull())
                    }
                }) { Text("Conservar historial y reiniciar") }
            },
            dismissButton = { TextButton(onClick = { confirmRestart = false }) { Text("Cancelar") } }
        )
    }
    message.takeIf { isMatchError(it) }?.let { Body(it, Rose) }
}

@Composable
private fun EventFormView(context: MatchContext, onNavigate: (Int) -> Unit) {
    val matchId = context.partidoId
    val scope = rememberCoroutineScope()
    var live by remember { mutableStateOf<MatchLiveModel?>(null) }
    var players by remember { mutableStateOf(emptyList<PlayerModel>()) }
    var selectedTeamId by remember { mutableStateOf("") }
    var selectedPlayerId by remember { mutableStateOf("") }
    val eventTypes = listOf("Gol", "Tarjeta", "Falta", "Penal", "Cambio", "Tiro de esquina", "Fuera de juego", "Saque lateral", "Saque de meta")
    var selectedType by remember { mutableStateOf("Gol") }
    var minuteInput by remember { mutableStateOf("") }
    var selectedAssistId by remember { mutableStateOf("") }
    var observations by remember { mutableStateOf("") }
    var events by remember { mutableStateOf(emptyList<MatchEventModel>()) }
    var message by remember { mutableStateOf("Conectando con Cloud Firestore…") }
    var saving by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(0L) }

    DisposableEffect(matchId) {
        val stopMatch = FirebaseMatchManager.observeMatch(
            matchId = matchId,
            onLiveChanged = {
                live = it
                if (it != null && (message == "Conectando con Cloud Firestore…" || message.startsWith("Error de carga:"))) message = ""
            },
            onEventsChanged = { events = it },
            onError = { message = "Error de carga: $it" },
            academiaId = context.academiaId,
            equipoContextoId = context.equipoId
        )
        val stopPlayers = FirebaseMatchManager.observePlayers(
            matchId = matchId,
            onPlayersChanged = { players = it },
            onError = { message = "Error de plantel: $it" },
            academiaId = context.academiaId,
            equipoContextoId = context.equipoId
        )
        onDispose {
            stopMatch()
            stopPlayers()
        }
    }

    val homeTeamId = live?.equipoLocalId.orEmpty()
    val awayTeamId = live?.equipoVisitanteId.orEmpty()
    val homeTeamName = live?.equipoLocalNombre.orEmpty()
    val awayTeamName = live?.equipoVisitanteNombre.orEmpty()
    LaunchedEffect(homeTeamId, awayTeamId) {
        if (homeTeamId.isNotBlank() && selectedTeamId !in listOf(homeTeamId, awayTeamId)) {
            selectedTeamId = homeTeamId
            selectedPlayerId = ""
            selectedAssistId = ""
        }
    }
    val teamPlayers = players.filter { it.equipoId == selectedTeamId }
    val selectedPlayer = teamPlayers.firstOrNull { it.jugadorId == selectedPlayerId }
    val teamAssists = teamPlayers.filter { it.jugadorId != selectedPlayerId }
    val selectedAssist = teamAssists.firstOrNull { it.jugadorId == selectedAssistId }
    val minute = minuteInput.toIntOrNull()
    val minuteValid = minute != null && minute in 0..130
    val authenticated = FirebaseAuth.getInstance().currentUser?.uid?.isNotBlank() == true
    val teamsLoaded = homeTeamId.isNotBlank() && awayTeamId.isNotBlank() && homeTeamId != awayTeamId
    val canSave = !saving && authenticated && live != null && teamsLoaded &&
        selectedType in eventTypes && selectedTeamId in listOf(homeTeamId, awayTeamId) && minuteValid

    Eyebrow(
        if (teamsLoaded) "${homeTeamName.uppercase()} VS. ${awayTeamName.uppercase()}"
        else "PARTIDO NO DISPONIBLE"
    )
    SectionTitle("Nuevo evento", "PARTIDO EN VIVO")
    MockCard {
        EventFormDropdown(
            label = "Tipo de evento",
            value = selectedType.ifBlank { "Selecciona un tipo" },
            options = eventTypes.map { it to it },
            onSelected = { selectedType = it }
        )
        OutlinedTextField(
            value = minuteInput,
            onValueChange = { minuteInput = it.filter(Char::isDigit).take(3) },
            label = { Text("Minuto") },
            supportingText = {
                Text(if (minuteValid) "Minuto $minute′" else "Ingresa un minuto entre 0 y 130")
            },
            isError = minuteInput.isNotBlank() && !minuteValid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Text("Equipo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    selectedTeamId = homeTeamId
                    selectedPlayerId = ""
                    selectedAssistId = ""
                },
                enabled = teamsLoaded && selectedTeamId != homeTeamId,
                modifier = Modifier.weight(1f)
            ) { Text(homeTeamName.ifBlank { "Equipo local" }) }
            Button(
                onClick = {
                    selectedTeamId = awayTeamId
                    selectedPlayerId = ""
                    selectedAssistId = ""
                },
                enabled = teamsLoaded && selectedTeamId != awayTeamId,
                modifier = Modifier.weight(1f)
            ) { Text(awayTeamName.ifBlank { "Equipo visitante" }) }
        }
        EventFormDropdown(
            label = "Jugador (opcional)",
            value = selectedPlayer?.let { "#${it.numero} ${it.nombre}" } ?: "Sin jugador / Desconocido",
            options = listOf("Sin jugador / Desconocido" to "") +
                teamPlayers.map { "#${it.numero} ${it.nombre}" to it.jugadorId },
            onSelected = {
                selectedPlayerId = it
                if (it == selectedAssistId) selectedAssistId = ""
            },
            enabled = selectedTeamId.isNotBlank()
        )
        if (selectedType == "Gol") {
            EventFormDropdown(
                label = "Asistencia (opcional)",
                value = selectedAssist?.let { "#${it.numero} ${it.nombre}" } ?: "Sin asistencia",
                options = listOf("Sin asistencia" to "") +
                    teamAssists.map { "#${it.numero} ${it.nombre}" to it.jugadorId },
                onSelected = { selectedAssistId = it },
                enabled = selectedTeamId.isNotBlank()
            )
        }
        OutlinedTextField(
            value = observations,
            onValueChange = { observations = it },
            label = { Text("Observaciones (opcional)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4
        )
        Notice("Si no conoces al jugador, guarda como «Sin jugador» y complétalo después.")
        if (!authenticated) {
            Body("Inicia sesión con una cuenta autorizada para registrar eventos.", Rose)
        }
        if (!teamsLoaded) {
            Body(
                "No se pudieron cargar los equipos del partido. El guardado estará disponible cuando Firebase proporcione sus datos.",
                Rose
            )
        }
        message.takeIf(String::isNotBlank)?.let {
            Body(it, if (it.startsWith("Error")) Rose else Forest)
        }
        Button(
            onClick = {
                if (!canSave || saving) return@Button
                saving = true
                message = "Guardando evento…"
                scope.launch {
                    val result = FirebaseMatchManager.registerEvent(
                        matchId = matchId,
                        tipo = selectedType,
                        minuto = minute,
                        periodo = live?.periodo ?: 1,
                        equipoId = selectedTeamId,
                        jugadorId = selectedPlayer?.jugadorId.orEmpty(),
                        jugadorNombre = selectedPlayer?.let { "#${it.numero} ${it.nombre}" }.orEmpty(),
                        asistenciaId = selectedAssist?.jugadorId.orEmpty(),
                        asistenciaNombre = selectedAssist?.let { "#${it.numero} ${it.nombre}" }.orEmpty(),
                        observaciones = observations.trim(),
                        academiaId = context.academiaId,
                        equipoContextoId = context.equipoId,
                        ejecucionId = live?.ejecucionId ?: "inicial"
                    )
                    saving = false
                    if (result.isSuccess) {
                        message = "Evento registrado en la cronología."
                        selectedType = ""
                        minuteInput = ""
                        selectedTeamId = ""
                        selectedPlayerId = ""
                        selectedAssistId = ""
                        observations = ""
                    } else {
                        message = "Error de Firebase: ${result.exceptionOrNull()?.message ?: "No se pudo guardar el evento."}"
                    }
                }
            },
            enabled = canSave,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (saving) "Guardando…" else "Guardar evento en cronología")
        }
    }
    SectionTitle("Cronología del partido", "${events.count { !it.anulado }} eventos")
    MockCard {
        val activeEvents = events.filterNot { it.anulado }.asReversed()
        if (activeEvents.isEmpty()) {
            Body("Los eventos del partido aparecerán aquí al sincronizarse con Firebase.")
        }
        activeEvents.take(10).forEachIndexed { index, event ->
            val teamName = when (event.equipoId) {
                homeTeamId -> homeTeamName
                awayTeamId -> awayTeamName
                else -> "Equipo desconocido"
            }
            val detail = buildString {
                append("$teamName · ${event.jugadorNombre.ifBlank { "Sin jugador" }}")
                if (event.asistenciaNombre.isNotBlank()) append(" · Asistencia: ${event.asistenciaNombre}")
                if (event.observaciones.isNotBlank()) append(" · ${event.observaciones}")
            }
            EventLine("${event.minuto}′ · ${event.periodo}T", event.tipo, detail)
            if (index < activeEvents.take(10).lastIndex) SoftDivider()
        }
    }
}

@Composable
private fun EventFormDropdown(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    onSelected: (String) -> Unit,
    enabled: Boolean = true
) {
    var expanded by remember(label) { mutableStateOf(false) }
    var search by remember(label) { mutableStateOf("") }
    if (options.size > 8) {
        OutlinedButton(onClick = { search = ""; expanded = true }, enabled = enabled,
            modifier = Modifier.fillMaxWidth()) { Text("$label: $value") }
        if (expanded) AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text("Elegir $label") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = search, onValueChange = { search = it },
                        label = { Text("Buscar por nombre o dorsal") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                    val filtered = options.filter { it.first.contains(search.trim(), ignoreCase = true) }
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(filtered, key = { it.second }) { (name, id) ->
                            TextButton(enabled = enabled, modifier = Modifier.fillMaxWidth(), onClick = {
                                onSelected(id)
                                expanded = false
                            }) { Text(name) }
                        }
                    }
                    if (filtered.isEmpty()) Text("No hay coincidencias.")
                }
            },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text("Cerrar") } }
        )
        return
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("$label: $value")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth(.9f)
        ) {
            options.forEach { (optionLabel, optionValue) ->
                DropdownMenuItem(
                    text = { Text(optionLabel) },
                    onClick = {
                        onSelected(optionValue)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun StatsView() {
    val context by MatchSelection.current.collectAsState()
    var teamStats by remember { mutableStateOf<TeamStatsModel?>(null) }
    var selectedTab by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Consultando estadísticas en Firestore…") }

    DisposableEffect(context) {
        val stopStats = FirebaseMatchManager.observeTeamStats(
            academiaId = context.academiaId,
            equipoId = context.equipoId,
            onStatsChanged = { stats ->
                teamStats = stats
                message = ""
            },
            onError = { message = "Error estadísticas: $it" }
        )
        onDispose { stopStats() }
    }

    val stats = teamStats ?: TeamStatsModel(equipoId = context.equipoId)

    Eyebrow("TEMPORADA 2026 · ANÁLISIS EN TIEMPO REAL")
    SectionTitle("Estadísticas del Equipo", "Cloud Firestore")

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MockCard(modifier = Modifier.weight(1f)) { Metric("${stats.totalPartidos}", "partidos") }
        MockCard(modifier = Modifier.weight(1f)) { Metric("${stats.victorias}–${stats.empates}–${stats.derrotas}", "G–E–P") }
        MockCard(modifier = Modifier.weight(1f)) { Metric("${stats.golesAFavor}", "goles") }
    }

    TabRow(selectedTabIndex = selectedTab) {
        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) { Text("General", modifier = Modifier.padding(vertical = 10.dp)) }
        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) { Text("Goles", modifier = Modifier.padding(vertical = 10.dp)) }
        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }) { Text("Asistencias", modifier = Modifier.padding(vertical = 10.dp)) }
        Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }) { Text("Disciplina", modifier = Modifier.padding(vertical = 10.dp)) }
        Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }) { Text("Plantel", modifier = Modifier.padding(vertical = 10.dp)) }
    }

    if (message.isNotBlank()) {
        Body(message, if (message.startsWith("Error")) Rose else Muted)
    }

    when (selectedTab) {
        0 -> {
            MockCard(containerColor = Forest) {
                Eyebrow("RENDIMIENTO GLOBAL", Lime)
                Text(
                    text = "${stats.porcentajeVictorias}% de victorias",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                val avgGoals = if (stats.totalPartidos > 0) "%.2f".format(stats.golesAFavor.toDouble() / stats.totalPartidos) else "0.0"
                Body("$avgGoals goles convertidos por partido · ${stats.victorias}V / ${stats.empates}E / ${stats.derrotas}D", Color.White.copy(alpha = .78f))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Metric("${stats.golesAFavor}", "a favor", valueColor = Color.White, labelColor = Color.White.copy(alpha = .75f))
                    Metric("${stats.golesEnContra}", "en contra", valueColor = Color.White, labelColor = Color.White.copy(alpha = .75f))
                    Metric("${if (stats.diferenciaGoles >= 0) "+" else ""}${stats.diferenciaGoles}", "diferencia", valueColor = Lime, labelColor = Color.White.copy(alpha = .75f))
                }
            }
            MockCard {
                SectionTitle("Fair Play y Disciplina")
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Metric("${stats.tarjetasAmarillasTotal}", "amarillas", valueColor = Color(0xFFFFC107))
                    Metric("${stats.tarjetasRojasTotal}", "rojas", valueColor = Rose)
                }
                Body("Calculado a partir de los eventos disciplinarios registrados en partidos.")
            }
        }
        1 -> {
            SectionTitle("Tabla de Goleadores")
            MockCard {
                val scorers = stats.jugadoresStats.filter { it.goles > 0 }
                if (scorers.isEmpty()) {
                    Body("No se han registrado goles en los partidos disputados.")
                } else {
                    scorers.forEachIndexed { idx, player ->
                        PlayerRow(
                            number = "${idx + 1}",
                            name = player.nombre,
                            detail = "Jugador de plantel",
                            state = "${player.goles} gol${if (player.goles > 1) "es" else ""}"
                        )
                        if (idx < scorers.lastIndex) SoftDivider()
                    }
                }
            }
        }
        2 -> {
            SectionTitle("Máximos Asistidores")
            MockCard {
                val passers = stats.jugadoresStats.filter { it.asistencias > 0 }.sortedByDescending { it.asistencias }
                if (passers.isEmpty()) {
                    Body("No se han registrado asistencias en los goles.")
                } else {
                    passers.forEachIndexed { idx, player ->
                        PlayerRow(
                            number = "${idx + 1}",
                            name = player.nombre,
                            detail = "Asistidor",
                            state = "${player.asistencias} asist."
                        )
                        if (idx < passers.lastIndex) SoftDivider()
                    }
                }
            }
        }
        3 -> {
            SectionTitle("Historial de Tarjetas")
            MockCard {
                val disciplined = stats.jugadoresStats.filter { it.tarjetasAmarillas > 0 || it.tarjetasRojas > 0 }
                    .sortedByDescending { it.tarjetasRojas * 3 + it.tarjetasAmarillas }
                if (disciplined.isEmpty()) {
                    Body("Excelente conducta: ¡Sin tarjetas en la temporada!")
                } else {
                    disciplined.forEachIndexed { idx, player ->
                        PlayerRow(
                            number = "●",
                            name = player.nombre,
                            detail = "Disciplina",
                            state = "${player.tarjetasAmarillas} amarillas · ${player.tarjetasRojas} rojas"
                        )
                        if (idx < disciplined.lastIndex) SoftDivider()
                    }
                }
            }
        }
        4 -> {
            SectionTitle("Plantel de Jugadores (${stats.jugadoresStats.size})")
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Buscar jugador por nombre") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            MockCard {
                val filtered = stats.jugadoresStats.filter { it.nombre.contains(searchQuery.trim(), ignoreCase = true) }
                if (filtered.isEmpty()) {
                    Body("No hay jugadores que coincidan.")
                } else {
                    filtered.forEachIndexed { idx, p ->
                        PlayerRow(
                            number = if (p.dorsal > 0) "${p.dorsal}" else "•",
                            name = p.nombre,
                            detail = "G: ${p.goles} · A: ${p.asistencias} · TA: ${p.tarjetasAmarillas} · TR: ${p.tarjetasRojas}",
                            state = "${p.goles}G / ${p.asistencias}A"
                        )
                        if (idx < filtered.lastIndex) SoftDivider()
                    }
                }
            }
        }
    }
}

private data class EventTypeCatalogItem(
    val id: String,
    val name: String,
    val category: String,
    val badgeColor: Color,
    val fields: String,
    val description: String,
    val rules: List<String>,
    val systemBehavior: String,
    val samplePayload: String
)

@Composable
private fun EventCatalogView() {
    val catalog = remember {
        listOf(
            EventTypeCatalogItem(
                id = "gol",
                name = "Gol",
                category = "ANOTACIÓN",
                badgeColor = Lime,
                fields = "Minuto · equipo · jugador* · asistencia",
                description = "Anotación válida para el equipo ejecutante.",
                rules = listOf(
                    "Suma 1 gol al marcador en vivo del partido.",
                    "Puede asignarse a un jugador específico o declararse como «Sin jugador».",
                    "Permite registrar opcionalmente el jugador que dio la asistencia."
                ),
                systemBehavior = "Sincroniza el marcador global y la cronología en tiempo real para todos los espectadores.",
                samplePayload = "{ tipo: 'Gol', minuto: 23, equipoId: 'los-cedros', jugadorNombre: 'Thiago Ramos', asistenciaNombre: 'Nicolás Paredes' }"
            ),
            EventTypeCatalogItem(
                id = "tarjeta_amarilla",
                name = "Tarjeta Amarilla",
                category = "SANCION",
                badgeColor = Color(0xFFFFC107),
                fields = "Minuto · equipo · jugador* · causa",
                description = "Amonestación disciplinaria por conducta o infracción.",
                rules = listOf(
                    "Amonesta formalmente al jugador en el partido.",
                    "Dos tarjetas amarillas en un mismo encuentro ocasionan la expulsión indirecta.",
                    "Acumulable para la tabla de conducta del torneo."
                ),
                systemBehavior = "Registra en la planilla oficial de disciplina del partido.",
                samplePayload = "{ tipo: 'Tarjeta', minuto: 41, equipoId: 'los-cedros', jugadorNombre: 'Diego Torres', observaciones: 'Tarjeta Amarilla - Falta táctica' }"
            ),
            EventTypeCatalogItem(
                id = "tarjeta_roja",
                name = "Tarjeta Roja",
                category = "SANCION",
                badgeColor = Rose,
                fields = "Minuto · equipo · jugador* · causa",
                description = "Expulsión inmediata del terreno de juego.",
                rules = listOf(
                    "El jugador abandona definitivamente el encuentro.",
                    "El equipo no puede sustituir al jugador expulsado.",
                    "Genera sanción o suspensión de partidos según el reglamento de la academia."
                ),
                systemBehavior = "Registra la baja por expulsión y actualiza la tabla disciplinaria.",
                samplePayload = "{ tipo: 'Tarjeta', minuto: 78, equipoId: 'los-cedros', jugadorNombre: 'Mateo Silva', observaciones: 'Tarjeta Roja - Juego brusco grave' }"
            ),
            EventTypeCatalogItem(
                id = "penal",
                name = "Penal",
                category = "INFRACCIÓN",
                badgeColor = Forest,
                fields = "Minuto · equipo · ejecutor · resultado",
                description = "Sanción de tiro libre directo desde el punto de penal.",
                rules = listOf(
                    "Ejecución a 11 metros del arco rival.",
                    "Si el penal convierte en gol, se debe registrar el evento de Gol correspondiente."
                ),
                systemBehavior = "Se contabiliza en el resumen táctico e historial de faltas graves.",
                samplePayload = "{ tipo: 'Penal', minuto: 55, equipoId: 'los-cedros', observaciones: 'Penal cobrado por mano en el área' }"
            ),
            EventTypeCatalogItem(
                id = "falta",
                name = "Falta",
                category = "INFRACCIÓN",
                badgeColor = Muted,
                fields = "Minuto · equipo · infractor · observación",
                description = "Infracción sancionada con tiro libre.",
                rules = listOf(
                    "Detiene el juego momentáneamente.",
                    "Se registra para llevar el cómputo de faltas cometidas por equipo."
                ),
                systemBehavior = "Actualiza las métricas de faltas e incidencias de la cronología.",
                samplePayload = "{ tipo: 'Falta', minuto: 12, equipoId: 'los-cedros', observaciones: 'Empujón en medio campo' }"
            ),
            EventTypeCatalogItem(
                id = "cambio",
                name = "Cambio",
                category = "SUSTITUCIÓN",
                badgeColor = Color(0xFF2196F3),
                fields = "Minuto · equipo · sale · entra",
                description = "Sustitución reglamentaria de un jugador de campo.",
                rules = listOf(
                    "El jugador que ingresa debe figurar en la planilla de suplentes del partido.",
                    "Permite llevar el control del tiempo jugado por sustituto."
                ),
                systemBehavior = "Actualiza la alineación activa del equipo en la cancha.",
                samplePayload = "{ tipo: 'Cambio', minuto: 60, equipoId: 'los-cedros', observaciones: 'Sale #7 Lucas / Entra #14 Gonzalo' }"
            ),
            EventTypeCatalogItem(
                id = "tiro_esquina",
                name = "Tiro de esquina",
                category = "REANUDACIÓN",
                badgeColor = Color(0xFF00BCD4),
                fields = "Minuto · equipo",
                description = "Reanudación del juego desde el vértice del campo.",
                rules = listOf(
                    "Concedido tras cruce de línea de meta por parte del equipo defensor."
                ),
                systemBehavior = "Registra en las estadísticas de saques de esquina.",
                samplePayload = "{ tipo: 'Tiro de esquina', minuto: 34, equipoId: 'los-cedros' }"
            ),
            EventTypeCatalogItem(
                id = "fuera_juego",
                name = "Fuera de juego",
                category = "REANUDACIÓN",
                badgeColor = Color(0xFFFF9800),
                fields = "Minuto · equipo · jugador",
                description = "Infracción por posición adelantada del atacante.",
                rules = listOf(
                    "El jugador atacante se encuentra más cerca de la línea de meta rival que el balón y el penúltimo adversario."
                ),
                systemBehavior = "Otorga tiro libre indirecto al rival.",
                samplePayload = "{ tipo: 'Fuera de juego', minuto: 19, equipoId: 'los-cedros' }"
            ),
            EventTypeCatalogItem(
                id = "saque_lateral",
                name = "Saque lateral",
                category = "REANUDACIÓN",
                badgeColor = Muted,
                fields = "Minuto · equipo",
                description = "Reanudación por salida de banda.",
                rules = listOf("Ejecución manual sobre la línea lateral."),
                systemBehavior = "Registra la posesión de banda.",
                samplePayload = "{ tipo: 'Saque lateral', minuto: 8, equipoId: 'los-cedros' }"
            ),
            EventTypeCatalogItem(
                id = "saque_meta",
                name = "Saque de meta",
                category = "REANUDACIÓN",
                badgeColor = Muted,
                fields = "Minuto · equipo",
                description = "Reanudación desde el área pequeña.",
                rules = listOf("Concedido cuando el atacante envía el balón por la línea de meta fuera del arco."),
                systemBehavior = "Registra la reanudación defensiva.",
                samplePayload = "{ tipo: 'Saque de meta', minuto: 15, equipoId: 'los-cedros' }"
            ),
            EventTypeCatalogItem(
                id = "inicio_fin",
                name = "Inicio / Fin de tiempo",
                category = "CONTROL",
                badgeColor = Lime,
                fields = "Minuto · periodo · tipo",
                description = "Transiciones oficiales de fase de partido.",
                rules = listOf(
                    "Inicio 1PT, Fin 1PT, Inicio 2PT, Fin del partido.",
                    "Sincroniza los relojes de todos los operadores y espectadores."
                ),
                systemBehavior = "Modifica la fase global (`PRIMER_TIEMPO`, `ENTRETIEMPO`, `SEGUNDO_TIEMPO`, `FINALIZADO`) en Firestore.",
                samplePayload = "{ tipo: 'Inicio', minuto: 0, periodo: 1, fase: 'PRIMER_TIEMPO' }"
            )
        )
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("TODOS") }
    var expandedItemId by remember { mutableStateOf<String?>(null) }
    var simulationItem by remember { mutableStateOf<EventTypeCatalogItem?>(null) }

    val categories = listOf("TODOS", "ANOTACIÓN", "SANCION", "INFRACCIÓN", "SUSTITUCIÓN", "REANUDACIÓN", "CONTROL")

    val filteredCatalog = remember(searchQuery, selectedCategory, catalog) {
        catalog.filter { item ->
            val matchesCategory = selectedCategory == "TODOS" || item.category.equals(selectedCategory, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() || item.name.contains(searchQuery.trim(), ignoreCase = true) || item.description.contains(searchQuery.trim(), ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }

    Eyebrow("REGLAMENTO & CATÁLOGO DE EVENTOS")
    SectionTitle("Catálogo de eventos", "${filteredCatalog.size} tipos de evento")

    MockCard(containerColor = Forest) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Eyebrow("VERSIÓN ACTUAL", Lime)
                Text("Catálogo v1.8", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Badge("SINCRONIZADO", color = Lime)
        }
        Body("Cambios visibles e instantáneos para todos los operadores de Live Operator.", Color.White.copy(alpha = .8f))
    }

    OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("Buscar evento por nombre o regla") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        categories.forEach { cat ->
            FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text(cat) }
            )
        }
    }

    Notice("Los eventos guardados preservan la versión y especificación del catálogo usada al ser registrados.")

    MockCard {
        if (filteredCatalog.isEmpty()) {
            Body("No se encontraron tipos de evento para el filtro aplicado.")
        }

        filteredCatalog.forEachIndexed { index, item ->
            val isExpanded = expandedItemId == item.id
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedItemId = if (isExpanded) null else item.id }
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Badge(item.category, color = item.badgeColor)
                        }
                        Text(item.fields, style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Text(if (isExpanded) "▲" else "▼", color = Muted)
                }

                if (isExpanded) {
                    Column(
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Body(item.description)
                        Text("Reglas de registro:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        item.rules.forEach { rule ->
                            Text("• $rule", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Comportamiento en Sistema:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Body(item.systemBehavior, color = Forest)

                        OutlinedButton(
                            onClick = { simulationItem = item },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) {
                            Text("Ver estructura de Firestore (Payload)")
                        }
                    }
                }

                if (index < filteredCatalog.lastIndex) SoftDivider()
            }
        }
    }

    if (simulationItem != null) {
        val sim = simulationItem!!
        AlertDialog(
            onDismissRequest = { simulationItem = null },
            title = { Text("Payload Firestore - ${sim.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Estructura técnica generada al registrar este evento:")
                    MockCard(containerColor = ForestDeep) {
                        Text(
                            text = sim.samplePayload,
                            color = Lime,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Body("Path en Firestore: academias/{a}/equipos/{e}/partidos/{p}/eventos/{eventoId}")
                }
            },
            confirmButton = {
                Button(onClick = { simulationItem = null }) {
                    Text("Entendido")
                }
            }
        )
    }
}
