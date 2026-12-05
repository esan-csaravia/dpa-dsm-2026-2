
package com.example.sportprog3.presentation.training

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.sportprog3.data.remote.AttendanceContext
import com.example.sportprog3.data.remote.AttendanceRecord
import com.example.sportprog3.data.remote.AttendanceRules
import com.example.sportprog3.data.remote.TrainingDirectoryState
import com.example.sportprog3.data.remote.TrainingExercise
import com.example.sportprog3.data.remote.TrainingRepository
import com.example.sportprog3.data.remote.TrainingSession
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.Eyebrow
import com.example.sportprog3.presentation.components.Metric
import com.example.sportprog3.presentation.components.MockCard
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.PlayerRow
import com.example.sportprog3.presentation.components.PrimaryAction
import com.example.sportprog3.presentation.components.ScreenFrame
import com.example.sportprog3.presentation.components.SecondaryAction
import com.example.sportprog3.presentation.components.SectionTitle
import com.example.sportprog3.presentation.components.SoftDivider
import com.example.sportprog3.presentation.components.toneForState

import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.Mint
import com.example.sportprog3.ui.theme.Rose
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.Timestamp



// =====================================================
// MODELOS DE US-009
// =====================================================

private data class EquipoAsistencia(
    val id: String,
    val nombre: String,
    val categoria: String,
    val division: String
) {
    val etiqueta: String
        get() = "$nombre · $categoria · División $division"
}

private data class SesionAsistencia(
    val id: String,
    val fecha: Timestamp?,
    val estado: String,
    val objetivo: String,
    val ubicacion: String,
    val confirmada: Boolean,
    val revision: Long,
    val membresiaIds: List<String>
)

private data class JugadorAsistencia(
    val membresiaId: String,
    val jugadorId: String,
    val jugadorUid: String?,
    val dorsal: Int,
    val nombre: String,
    val posicion: String
)

private val ESTADOS_ASISTENCIA = listOf(
    "Presente",
    "Tarde",
    "Ausente"
)

private fun formatoFecha(fecha: Timestamp?): String {
    if (fecha == null) return "Fecha no registrada"

    return SimpleDateFormat(
        "dd/MM/yyyy · HH:mm",
        Locale("es", "PE")
    ).format(fecha.toDate())
}

private fun DocumentSnapshot.convertirEquipo(): EquipoAsistencia? {
    if (!exists() || getString("estado") != "ACTIVO") {
        return null
    }

    return EquipoAsistencia(
        id = id,
        nombre = getString("nombre") ?: id,
        categoria = getString("categoria") ?: "Sin categoría",
        division = getString("division") ?: "Sin división"
    )
}

private fun DocumentSnapshot.convertirSesion(): SesionAsistencia {
    val ids = (get("membresiaIdsSesion") as? List<*>)
        ?.filterIsInstance<String>()
        ?.distinct()
        .orEmpty()

    return SesionAsistencia(
        id = id,
        fecha = getTimestamp("fecha"),
        estado = getString("estado") ?: "SIN_ESTADO",
        objetivo = getString("objetivo") ?: "Sin objetivo registrado",
        ubicacion = getString("ubicacion") ?: "Sin ubicación",
        confirmada = getBoolean("asistenciaConfirmada") == true,
        revision = getLong("revision") ?: 0L,
        membresiaIds = ids
    )
}

// =====================================================
// NAVEGACIÓN ORIGINAL
// =====================================================

@Composable
fun TrainingScreens(
    screen: Int,
    onNavigate: (Int) -> Unit = {},
    selectedSession: TrainingSession? = null,
    onSessionSelected: (TrainingSession) -> Unit = {}
) {
    ScreenFrame {
        if (screen == 8) {
            TrainingPlan(onNavigate = onNavigate, onSessionSelected = onSessionSelected)
        } else {
            Attendance(session = selectedSession)
        }
    }
}

// =====================================================
// US-008: PLAN DE ENTRENAMIENTO
// SE CONSERVA LA PANTALLA DEL COMPAÑERO
// =====================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrainingPlan(
    onNavigate: (Int) -> Unit,
    onSessionSelected: (TrainingSession) -> Unit
) {
    var directory by remember { mutableStateOf(TrainingDirectoryState()) }
    var selectedSessionId by remember { mutableStateOf("") }
    var formKey by remember { mutableIntStateOf(0) }
    var selectedTeamId by remember { mutableStateOf("") }
    var expandedTeamDropdown by remember { mutableStateOf(false) }
    var showSessionPicker by remember { mutableStateOf(false) }
    var showTeamPicker by remember { mutableStateOf(false) }
    var showLibrary by remember { mutableStateOf(false) }
    var showNewExercise by remember { mutableStateOf(false) }
    var date by remember(formKey) { mutableStateOf(today()) }
    var time by remember(formKey) { mutableStateOf("17:00") }
    var field by remember(formKey) { mutableStateOf("") }
    var duration by remember(formKey) { mutableStateOf("90") }
    var objective by remember(formKey) { mutableStateOf("") }
    val exercises = remember(formKey) { mutableStateListOf<TrainingExercise>() }
    var saving by remember { mutableStateOf(false) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    var savingExercise by remember { mutableStateOf(false) }
    var newExerciseName by remember { mutableStateOf("") }
    var newExerciseDescription by remember { mutableStateOf("") }
    var newExerciseCategory by remember { mutableStateOf("") }
    var newExerciseDuration by remember { mutableStateOf("15") }
    var libraryError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        val stopObserving = TrainingRepository.observeDirectory { directory = it }
        onDispose { stopObserving() }
    }

    val selectedSession = directory.sessions.firstOrNull { it.id == selectedSessionId }
    val selectedTeam = directory.teams.firstOrNull { it.id == selectedTeamId }

    LaunchedEffect(directory.sessions, formKey) {
        if (selectedSessionId.isBlank() && directory.sessions.isNotEmpty() && formKey == 0) {
            val session = directory.sessions.first()
            selectedSessionId = session.id
            selectedTeamId = session.teamId
            date = session.date
            time = session.time
            field = session.field
            duration = session.durationMinutes.toString()
            objective = session.objective
            exercises.clear()
            exercises.addAll(session.exercises)
            onSessionSelected(session)
        }
        if (selectedTeamId.isBlank() && directory.teams.isNotEmpty()) {
            selectedTeamId = directory.teams.first().id
        }
    }

    Eyebrow(directory.academyName.ifBlank { "ACADEMIA" }.uppercase())
    SectionTitle("Sesión de entrenamiento")
    if (directory.sessions.isNotEmpty()) {
        SecondaryAction(
            "Sesión: ${selectedSession?.date ?: "Seleccionar guardada"} · ${selectedSession?.teamName ?: "Elegir"}",
            onClick = { showSessionPicker = true }
        )
    }
    if (directory.canManage && directory.academyId.isNotBlank()) {
        SecondaryAction("＋ Crear una nueva sesión", onClick = {
            selectedSessionId = ""
            selectedTeamId = directory.teams.firstOrNull()?.id.orEmpty()
            formKey++
            saveMessage = null
            date = today()
            time = "17:00"
            field = ""
            duration = "90"
            objective = ""
            exercises.clear()
        })
    }

    directory.error?.let { Notice(it, warning = true) }
    if (directory.loading) Notice("Cargando categorías, sesiones y biblioteca…")
    if (directory.academyId.isBlank() && !directory.loading) {
        Notice("Asocia tu usuario a una academia para crear y consultar sesiones.", warning = true)
    }
    if (!directory.canManage && directory.academyId.isNotBlank()) {
        Notice("Tu rol puede consultar, pero solo Entrenador o Administrador puede guardar sesiones.")
    }

    SectionTitle("Datos de la sesión")
    MockCard {
        OutlinedTextField(
            value = date,
            onValueChange = { date = it },
            label = { Text("Fecha (AAAA-MM-DD)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = time,
            onValueChange = { time = it },
            label = { Text("Hora (HH:MM)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        ExposedDropdownMenuBox(
            expanded = expandedTeamDropdown,
            onExpandedChange = { if (!saving && directory.teams.isNotEmpty()) expandedTeamDropdown = it }
        ) {
            OutlinedTextField(
                value = selectedTeam?.name ?: if (directory.teams.isEmpty()) "Cargando categorías…" else "Selecciona una categoría",
                onValueChange = {},
                readOnly = true,
                label = { Text("Categoría / Equipo del entrenamiento") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expandedTeamDropdown) },
                modifier = Modifier.menuAnchor().fillMaxWidth(),
                enabled = !saving && directory.teams.isNotEmpty(),
                shape = RoundedCornerShape(14.dp)
            )
            ExposedDropdownMenu(
                expanded = expandedTeamDropdown,
                onDismissRequest = { expandedTeamDropdown = false }
            ) {
                directory.teams.forEach { team ->
                    DropdownMenuItem(
                        text = { Text(team.name, fontWeight = FontWeight.Bold) },
                        onClick = {
                            selectedTeamId = team.id
                            expandedTeamDropdown = false
                        }
                    )
                }
            }
        }
        OutlinedTextField(
            value = field,
            onValueChange = { field = it },
            label = { Text("Cancha") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = duration,
            onValueChange = { duration = it.filter(Char::isDigit).take(3) },
            label = { Text("Duración total (minutos)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
    }

    SectionTitle("Objetivo principal")
    OutlinedTextField(
        value = objective,
        onValueChange = { objective = it },
        label = { Text("¿Qué se busca mejorar en esta sesión?") },
        modifier = Modifier.fillMaxWidth(),
        minLines = 2
    )

    SectionTitle("Ejercicios", "＋ Biblioteca")
    SecondaryAction("Agregar ejercicio desde la biblioteca", onClick = {
        libraryError = null
        showLibrary = true
    })
    if (exercises.isEmpty()) {
        Notice("Agrega ejercicios desde la biblioteca para completar el plan.")
    } else {
        MockCard {
            exercises.forEachIndexed { index, exercise ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exercise.name, fontWeight = FontWeight.SemiBold)
                            if (exercise.description.isNotBlank()) Body(exercise.description)
                            if (exercise.category.isNotBlank()) Body(exercise.category)
                        }
                        TextButton(onClick = { exercises.removeAt(index) }) { Text("Quitar") }
                    }
                    OutlinedTextField(
                        value = exercise.durationMinutes.toString(),
                        onValueChange = { value ->
                            val minutes = value.filter(Char::isDigit).take(3).toIntOrNull() ?: 0
                            exercises[index] = exercise.copy(durationMinutes = minutes)
                        },
                        label = { Text("Duración (min)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (index < exercises.lastIndex) SoftDivider()
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MockCard(modifier = Modifier.weight(1f)) {
            Metric(exercises.size.toString(), "ejercicios")
        }
        MockCard(modifier = Modifier.weight(1f)) {
            Metric("${exercises.sumOf { it.durationMinutes }}′", "planificados")
        }
    }

    saveMessage?.let { Notice(it, warning = it.startsWith("No se pudo")) }
    PrimaryAction(
        text = if (saving) "Guardando sesión…" else "Guardar sesión",
        enabled = directory.canManage && directory.academyId.isNotBlank() && !saving,
        onClick = {
            val totalMinutes = duration.toIntOrNull()
            if (directory.academyId.isBlank()) {
                saveMessage = "No se pudo guardar: Tu usuario no está asociado a una academia."
            } else if (selectedTeam == null) {
                saveMessage = "No se pudo guardar: Selecciona la categoría o equipo de esta sesión."
            } else if (date.isBlank()) {
                saveMessage = "No se pudo guardar: Ingresa la fecha de la sesión (AAAA-MM-DD)."
            } else if (time.isBlank()) {
                saveMessage = "No se pudo guardar: Ingresa la hora de la sesión."
            } else if (totalMinutes == null || totalMinutes <= 0) {
                saveMessage = "No se pudo guardar: Ingresa una duración total válida en minutos."
            } else {
                saving = true
                saveMessage = "Guardando cambios en Firestore…"
                val draft = TrainingSession(
                    id = selectedSessionId,
                    date = date.trim(),
                    time = time.trim(),
                    teamId = selectedTeam.id,
                    teamName = selectedTeam.name,
                    field = field.trim().ifBlank { "Cancha principal" },
                    durationMinutes = totalMinutes,
                    objective = objective.trim(),
                    exercises = exercises.toList()
                )
                scope.launch {
                    val result = TrainingRepository.saveSession(draft)
                    saving = false
                    if (result.isSuccess) {
                        val saved = draft.copy(id = result.getOrThrow())
                        selectedSessionId = saved.id
                        saveMessage = "¡Sesión guardada en Firestore correctamente!"
                        onSessionSelected(saved)
                    } else {
                        saveMessage = "No se pudo guardar: ${
                            result.exceptionOrNull()?.localizedMessage ?: "error inesperado"
                        }"
                    }
                }
            }
        }
    )
    PrimaryAction(
        text = "Registrar asistencia",
        enabled = selectedSession != null || selectedSessionId.isBlank() && date.isNotBlank() && selectedTeam != null,
        onClick = {
            val session = selectedSession ?: TrainingSession(
                id = selectedSessionId,
                date = date,
                time = time,
                teamId = selectedTeam?.id.orEmpty(),
                teamName = selectedTeam?.name.orEmpty(),
                field = field,
                durationMinutes = duration.toIntOrNull() ?: 0,
                objective = objective,
                exercises = exercises.toList()
            )
            onSessionSelected(session)
            onNavigate(9)
        }
    )

    if (showSessionPicker) {
        AlertDialog(
            onDismissRequest = { showSessionPicker = false },
            title = { Text("Sesiones guardadas") },
            text = {
                Column {
                    directory.sessions.forEach { session ->
                        TextButton(
                            onClick = {
                                selectedSessionId = session.id
                                selectedTeamId = session.teamId
                                date = session.date
                                time = session.time
                                field = session.field
                                duration = session.durationMinutes.toString()
                                objective = session.objective
                                exercises.clear()
                                exercises.addAll(session.exercises)
                                onSessionSelected(session)
                                showSessionPicker = false
                            }
                        ) {
                            Text("${session.date} · ${session.teamName} · ${session.objective}")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSessionPicker = false }) { Text("Cerrar") }
            }
        )
    }

    if (showTeamPicker) {
        ChoiceDialog(
            title = "Seleccionar categoría",
            options = directory.teams.map { it.id to it.name },
            onSelect = { selectedTeamId = it; showTeamPicker = false },
            onDismiss = { showTeamPicker = false }
        )
    }

    if (showLibrary) {
        AlertDialog(
            onDismissRequest = { showLibrary = false },
            title = { Text("Biblioteca de ejercicios") },
            text = {
                Column {
                    libraryError?.let { Body(it, Rose) }
                    if (directory.library.isEmpty()) {
                        Body("La biblioteca de esta academia aún está vacía.")
                    }
                    directory.library.forEach { exercise ->
                        TextButton(
                            onClick = {
                                exercises.add(exercise)
                                showLibrary = false
                            }
                        ) {
                            Text(
                                listOf(
                                    exercise.name,
                                    exercise.durationMinutes.takeIf { it > 0 }?.let { "$it min" },
                                    exercise.category.takeIf(String::isNotBlank)
                                ).filterNotNull().joinToString(" · ")
                            )
                        }
                    }
                    TextButton(onClick = { showNewExercise = true }) {
                        Text("＋ Crear ejercicio reutilizable")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLibrary = false }) { Text("Cerrar") } }
        )
    }

    if (showNewExercise) {
        AlertDialog(
            onDismissRequest = { if (!savingExercise) showNewExercise = false },
            title = { Text("Nuevo ejercicio de biblioteca") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newExerciseName,
                        onValueChange = { newExerciseName = it },
                        label = { Text("Nombre") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newExerciseDescription,
                        onValueChange = { newExerciseDescription = it },
                        label = { Text("Descripción") },
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = newExerciseCategory,
                        onValueChange = { newExerciseCategory = it },
                        label = { Text("Tipo o categoría") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newExerciseDuration,
                        onValueChange = { newExerciseDuration = it.filter(Char::isDigit).take(3) },
                        label = { Text("Duración (minutos)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !savingExercise && directory.canManage &&
                        newExerciseName.isNotBlank() && (newExerciseDuration.toIntOrNull() ?: 0) > 0,
                    onClick = {
                        savingExercise = true
                        scope.launch {
                            val result = TrainingRepository.createLibraryExercise(
                                TrainingExercise(
                                    id = "",
                                    name = newExerciseName,
                                    description = newExerciseDescription,
                                    category = newExerciseCategory,
                                    durationMinutes = newExerciseDuration.toIntOrNull() ?: 0
                                )
                            )
                            savingExercise = false
                            if (result.isSuccess) {
                                newExerciseName = ""
                                newExerciseDescription = ""
                                newExerciseCategory = ""
                                newExerciseDuration = "15"
                                showNewExercise = false
                            } else {
                                libraryError = result.exceptionOrNull()?.localizedMessage
                                    ?: "No se pudo guardar el ejercicio."
                            }
                        }
                    }
                ) { Text(if (savingExercise) "Guardando…" else "Guardar en biblioteca") }
            },
            dismissButton = {
                TextButton(enabled = !savingExercise, onClick = { showNewExercise = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

// =====================================================
// US-009: REGISTRAR ASISTENCIA AL ENTRENAMIENTO
// =====================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (id, name) ->
                    TextButton(onClick = { onSelect(id) }) { Text(name) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

private data class PlayerAttendanceItem(
    val id: String,
    val number: String,
    val name: String,
    val detail: String
)

@Composable
private fun Attendance(session: TrainingSession?) {
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    val scope = rememberCoroutineScope()

    var players by remember { mutableStateOf<List<PlayerAttendanceItem>>(emptyList()) }
    var attendanceState by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    var academyId by remember { mutableStateOf("") }
    var currentSession by remember { mutableStateOf(session) }
    var availableSessions by remember { mutableStateOf<List<TrainingSession>>(emptyList()) }
    var showSessionPicker by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loadedContext by remember { mutableStateOf<AttendanceContext?>(null) }
    var canManage by remember { mutableStateOf(false) }

    LaunchedEffect(session) {
        if (session != null) currentSession = session
    }

    LaunchedEffect(Unit) {
        val user = auth.currentUser ?: return@LaunchedEffect
        try {
            val userDoc = firestore.collection("usuarios").document(user.uid).get().await()
            val resolvedAcademy = userDoc.getString("academiaId").orEmpty().trim()
            canManage = TrainingRepository.canManageRole(userDoc.getString("rol").orEmpty().trim())
            if (resolvedAcademy.isNotBlank()) {
                academyId = resolvedAcademy
                val snapshot = firestore.collection("academias").document(resolvedAcademy)
                    .collection("entrenamientos").get().await()
                availableSessions = snapshot.documents.map { doc ->
                    TrainingSession(
                        id = doc.id,
                        date = doc.getString("fecha").orEmpty(),
                        time = doc.getString("hora").orEmpty(),
                        teamId = doc.getString("equipoId").orEmpty(),
                        teamName = doc.getString("equipoNombre").orEmpty(),
                        field = doc.getString("cancha").orEmpty(),
                        durationMinutes = (doc.getLong("duracionMinutos") ?: 0L).toInt(),
                        objective = doc.getString("objetivo").orEmpty(),
                        exercises = emptyList()
                    )
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Non-fatal
        }
    }

    val activeSession = currentSession ?: availableSessions.firstOrNull()

    LaunchedEffect(activeSession, academyId) {
        // Clear previous state immediately when session or academy changes to prevent stale results
        players = emptyList()
        attendanceState = emptyMap()
        loadError = null
        loadedContext = null

        val user = auth.currentUser
        if (user == null) {
            loadError = "Debes iniciar sesión con un usuario asociado a una academia para gestionar la asistencia."
            loading = false
            return@LaunchedEffect
        }

        val resolvedAcademy = academyId.trim()
        if (resolvedAcademy.isBlank()) {
            loadError = "Tu usuario todavía no está asociado a una academia."
            loading = false
            return@LaunchedEffect
        }

        val sess = activeSession
        if (sess == null) {
            loading = false
            return@LaunchedEffect
        }

        val teamId = sess.teamId.trim()
        if (teamId.isBlank()) {
            loadError = "La sesión seleccionada no tiene una categoría o equipo asignado."
            loading = false
            return@LaunchedEffect
        }

        loading = true
        try {
            val snapshot = firestore.collection("academias").document(resolvedAcademy)
                .collection("equipos").document(teamId)
                .collection("membresiasEquipo")
                .whereEqualTo("estado", "ACTIVA")
                .get()
                .await()

            val loadedList = if (!snapshot.isEmpty) {
                snapshot.documents.map { doc ->
                    val name = doc.getString("nombreDeportivo")
                        ?: doc.getString("nombre")
                        ?: doc.getString("name")
                        ?: "Jugador"
                    val dorsal = doc.getLong("dorsal")?.toString()
                        ?: doc.getLong("numero")?.toString()
                        ?: "—"
                    val pos = doc.getString("posicion") ?: "Jugador"
                    PlayerAttendanceItem(doc.id, dorsal, name, pos)
                }.sortedBy { it.number.toIntOrNull() ?: Int.MAX_VALUE }
            } else {
                emptyList()
            }

            players = loadedList
            val readContext = AttendanceContext(user.uid, resolvedAcademy, teamId, sess.id)
            if (loadedList.isEmpty()) {
                loadedContext = readContext
                loading = false
                return@LaunchedEffect
            }

            val legacyRecords = mutableListOf<AttendanceRecord>()
            val canonicalRecords = mutableListOf<AttendanceRecord>()

            // 1. Fetch legacy "asistencia" (singular). A failure here must NOT be ignored:
            // it propagates to the outer handler, sets loadError and blocks saving.
            val legacySnap = firestore.collection("academias").document(resolvedAcademy)
                .collection("entrenamientos").document(sess.id)
                .collection("asistencia")
                .get()
                .await()

            legacySnap.documents.forEach { attDoc ->
                legacyRecords.add(
                    AttendanceRecord(
                        docId = attDoc.id,
                        jugadorId = attDoc.getString("jugadorId"),
                        membresiaId = attDoc.getString("membresiaId"),
                        estado = attDoc.getString("estado").orEmpty()
                    )
                )
            }

            // 2. Fetch canonical "asistencias" (plural) taking precedence
            val canonicalSnap = firestore.collection("academias").document(resolvedAcademy)
                .collection("entrenamientos").document(sess.id)
                .collection("asistencias")
                .get()
                .await()

            canonicalSnap.documents.forEach { attDoc ->
                canonicalRecords.add(
                    AttendanceRecord(
                        docId = attDoc.id,
                        jugadorId = attDoc.getString("jugadorId"),
                        membresiaId = attDoc.getString("membresiaId"),
                        estado = attDoc.getString("estado").orEmpty()
                    )
                )
            }

            attendanceState = AttendanceRules.mergeAttendance(
                rosterPlayerIds = loadedList.map { it.id },
                legacyRecords = legacyRecords,
                canonicalRecords = canonicalRecords
            )
            loadedContext = readContext
            loading = false
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = "Error al consultar la lista de asistencia: ${e.localizedMessage ?: "error de Firestore"}"
            loading = false
        }
    }

    val displayPlayers = players
    val currentMap = attendanceState

    val presentesCount = displayPlayers.count { currentMap[it.id] == "Presente" }
    val tardeCount = displayPlayers.count { currentMap[it.id] == "Tarde" }
    val ausentesCount = displayPlayers.count { currentMap[it.id] == "Ausente" }

    Eyebrow(
        activeSession?.let { "${it.date} · ${it.time} · ${it.teamName}" }
            ?: "CONTROL DE ASISTENCIA"
    )
    SectionTitle(
        "Control de asistencia",
        if (availableSessions.isNotEmpty()) "Cambiar sesión" else null
    )
    if (availableSessions.isNotEmpty()) {
        SecondaryAction(
            text = "Sesión activa: ${activeSession?.date ?: "Seleccionar"} · ${activeSession?.teamName ?: "Equipo"}",
            onClick = { showSessionPicker = true }
        )
    }

    activeSession?.let {
        Body("${it.field} · Sesión de ${it.durationMinutes} min")
    } ?: Notice("Selecciona una sesión de entrenamiento para gestionar la asistencia.", warning = true)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MockCard(modifier = Modifier.weight(1f)) { Metric(presentesCount.toString(), "presentes") }
        MockCard(modifier = Modifier.weight(1f)) { Metric(tardeCount.toString(), "tarde") }
        MockCard(modifier = Modifier.weight(1f)) { Metric(ausentesCount.toString(), "ausentes") }
    }

    Notice("Marca un estado por jugador. Puedes corregirlo antes de guardar.")

    if (loading) {
        Notice("Cargando lista de asistencia...")
    } else if (loadError != null) {
        Notice(loadError!!, warning = true)
    } else if (displayPlayers.isEmpty()) {
        Notice("No hay jugadores activos registrados en este equipo.", warning = false)
    } else {
        MockCard {
            displayPlayers.forEachIndexed { index, player ->
                val currentState = currentMap[player.id] ?: "Presente"
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PlayerRow(player.number, player.name, player.detail, currentState, toneForState(currentState))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ESTADOS_ASISTENCIA.forEach { stateOption ->
                            val isSelected = currentState == stateOption
                            TextButton(
                                onClick = {
                                    attendanceState = attendanceState.toMutableMap().apply { put(player.id, stateOption) }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (isSelected) "✔ $stateOption" else stateOption,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Forest else Color.Gray
                                )
                            }
                        }
                    }
                }
                if (index < displayPlayers.lastIndex) SoftDivider()
            }
        }
    }

    saveMessage?.let { Body(it, if (it.contains("error", ignoreCase = true) || it.contains("no se pudo", ignoreCase = true)) Rose else Forest) }

    val currentContext = auth.currentUser?.uid?.let { uid ->
        activeSession?.let { AttendanceContext(uid, academyId.trim(), it.teamId.trim(), it.id) }
    }
    val canSave = AttendanceRules.isSaveEligible(
        currentContext = currentContext,
        loadedContext = loadedContext,
        canManage = canManage,
        playerCount = displayPlayers.size,
        isLoading = loading,
        isSaving = saving,
        loadError = loadError
    )

    PrimaryAction(
        text = if (saving) "Guardando asistencia…" else "Guardar asistencia",
        enabled = canSave,
        onClick = {
            if (!canSave) {
                saveMessage = "No se puede guardar: Verifica la sesión seleccionada y los datos cargados."
                return@PrimaryAction
            }
            val sess = activeSession ?: return@PrimaryAction
            val user = auth.currentUser ?: return@PrimaryAction
            val uid = user.uid
            saving = true
            saveMessage = null

            scope.launch {
                try {
                    val batch = firestore.batch()
                    val asistenciaCollection = firestore.collection("academias").document(academyId)
                        .collection("entrenamientos").document(sess.id)
                        .collection("asistencias")

                    displayPlayers.forEach { player ->
                        val st = currentMap[player.id] ?: "Presente"
                        val docRef = asistenciaCollection.document(player.id)
                        val attData = mapOf(
                            "academiaId" to academyId,
                            "equipoId" to sess.teamId,
                            "entrenamientoId" to sess.id,
                            "jugadorId" to player.id,
                            "membresiaId" to player.id,
                            "nombre" to player.name,
                            "dorsal" to player.number,
                            "estado" to st,
                            "actualizadoPor" to uid,
                            "actualizadoEn" to Timestamp.now()
                        )
                        batch.set(docRef, attData, SetOptions.merge())
                    }

                    val sessionRef = firestore.collection("academias").document(academyId)
                        .collection("entrenamientos").document(sess.id)
                    batch.set(
                        sessionRef,
                        mapOf(
                            "asistenciaConfirmada" to true,
                            "resumenAsistencia" to mapOf(
                                "Presente" to presentesCount,
                                "Tarde" to tardeCount,
                                "Ausente" to ausentesCount
                            ),
                            "editadoPor" to uid,
                            "editadoEn" to Timestamp.now()
                        ),
                        SetOptions.merge()
                    )

                    batch.commit().await()
                    saving = false
                    saveMessage = "¡Asistencia guardada en Firestore correctamente!"
                } catch (e: kotlinx.coroutines.CancellationException) {
                    saving = false
                    throw e
                } catch (e: Exception) {
                    saving = false
                    saveMessage = "No se pudo guardar la asistencia: ${e.localizedMessage ?: "error en Firestore"}"
                }
            }
        }
    )

    if (showSessionPicker && availableSessions.isNotEmpty()) {
        ChoiceDialog(
            title = "Seleccionar sesión",
            options = availableSessions.map { it.id to "${it.date} · ${it.teamName} · ${it.objective}" },
            onSelect = { selectedId ->
                availableSessions.firstOrNull { it.id == selectedId }?.let { currentSession = it }
                showSessionPicker = false
            },
            onDismiss = { showSessionPicker = false }
        )
    }
}

private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

