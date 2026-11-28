package com.example.sportprog3.presentation.teams

import com.example.sportprog3.data.remote.DemoRecruitmentRepository
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sportprog3.data.remote.AcademyTeam
import com.example.sportprog3.data.remote.CoachManagementRepository
import com.example.sportprog3.data.remote.DirectoryCoach
import com.example.sportprog3.data.remote.FirebaseMatchManager
import com.example.sportprog3.data.remote.RosterSportsRepository
import com.example.sportprog3.data.remote.TeamDirectoryState
import com.example.sportprog3.data.remote.TeamPlayer
import com.example.sportprog3.data.remote.TeamRepository
import com.example.sportprog3.presentation.components.Avatar
import com.example.sportprog3.presentation.components.Badge
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.Eyebrow
import com.example.sportprog3.presentation.components.Metric
import com.example.sportprog3.presentation.components.MockCard
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.PlayerRow
import com.example.sportprog3.presentation.components.ScreenFrame
import com.example.sportprog3.presentation.components.SecondaryAction
import com.example.sportprog3.presentation.components.SectionTitle
import com.example.sportprog3.presentation.components.SoftDivider
import com.example.sportprog3.presentation.components.toneForState
import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.Mint
import com.example.sportprog3.ui.theme.Rose
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun TeamScreens(
    screen: Int,
    selectedTeam: AcademyTeam?,
    canManageCoaches: Boolean,
    onTeamSelected: (AcademyTeam) -> Unit,
    onNavigate: (Int) -> Unit = {}
) {
    ScreenFrame {
        when (screen) {
            4 -> TeamsView(onOpenTeam = {
                onTeamSelected(it)
                onNavigate(5)
            })
            5 -> RosterView(
                selectedTeam,
                canManageCoaches = canManageCoaches,
                onBack = { onNavigate(4) },
                onOpenMatches = { onNavigate(36) }
            )
            6 -> PlayerProfileScreen()
            7 -> MonthlyDuesScreen()
        }
    }
}

// =====================================================
// US-004: EQUIPOS Y CATEGORÍAS
// =====================================================

@Composable
private fun TeamsView(onOpenTeam: (AcademyTeam) -> Unit) {
    var directory by remember { mutableStateOf(TeamDirectoryState()) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newTeamName by remember { mutableStateOf("") }
    var newTeamCategory by remember { mutableStateOf("") }
    var newTeamDivision by remember { mutableStateOf("") }
    var newTeamLocation by remember { mutableStateOf("") }
    var createError by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        val stopObserving = TeamRepository.observeTeams { directory = it }
        onDispose { stopObserving() }
    }

    Eyebrow(directory.academyName.ifBlank { "ACADEMIA" }.uppercase())
    Text("Tus equipos", style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold, color = Forest)
    Body(
        when {
            directory.loading -> "Cargando equipos de tu academia…"
            directory.academyId.isBlank() -> "Los equipos se consultan únicamente dentro de la academia asociada a tu usuario."
            else -> "Gestiona tus categorías y consulta sus planteles."
        }
    )
    directory.error?.let { Notice(it, warning = true) }

    if (directory.loading && directory.teams.isEmpty()) {
        Notice("Conectando con la base de datos…")
    } else if (directory.teams.isEmpty() && directory.error == null) {
        Notice("Todavía no hay equipos registrados en esta academia.")
    }

    directory.teams.forEach { team ->
        MockCard(modifier = Modifier.clickable { onOpenTeam(team) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Eyebrow(team.season.ifBlank { "EQUIPO" })
                    Text(team.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Body(team.playerCount?.let { "$it jugadores en el plantel" } ?: "Consultando plantel…")
                    Body("👤 DT / Coach: ${team.coachName?.ifBlank { "Sin DT asignado" } ?: "Sin DT asignado"}",
                        color = if (team.coachName.isNullOrBlank() || team.coachName == "Sin DT asignado") Rose else Forest)
                }
                TextButton(onClick = { onOpenTeam(team) }) {
                    Text("Ver")
                }
            }
        }
    }

    if (directory.canCreate) {
        com.example.sportprog3.presentation.components.PrimaryAction(
            text = "＋ Nuevo equipo o categoría",
            enabled = directory.academyId.isNotBlank(),
            onClick = {
                createError = null
                showCreateDialog = true
            }
        )
    } else if (directory.academyId.isNotBlank()) {
        Notice("Tu rol puede consultar los equipos, pero no tiene permiso para registrar categorías.")
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { if (!creating) showCreateDialog = false },
            title = { Text("Nuevo equipo o categoría") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newTeamName,
                        onValueChange = { newTeamName = it },
                        label = { Text("Nombre del equipo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newTeamCategory,
                        onValueChange = { newTeamCategory = it },
                        label = { Text("Categoría") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newTeamDivision,
                        onValueChange = { newTeamDivision = it },
                        label = { Text("División (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newTeamLocation,
                        onValueChange = { newTeamLocation = it },
                        label = { Text("Cancha o ubicación habitual (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    createError?.let { Body(it, Rose) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !creating && newTeamName.isNotBlank() && newTeamCategory.isNotBlank(),
                    onClick = {
                        creating = true
                        createError = null
                        scope.launch {
                            val result = TeamRepository.createTeam(newTeamName, newTeamCategory, newTeamDivision, newTeamLocation)
                            creating = false
                            if (result.isSuccess) {
                                newTeamName = ""
                                newTeamCategory = ""
                                newTeamDivision = ""
                                newTeamLocation = ""
                                showCreateDialog = false
                            } else {
                                createError = result.exceptionOrNull()?.localizedMessage
                                    ?: "No se pudo registrar la categoría."
                            }
                        }
                    }
                ) { Text(if (creating) "Guardando…" else "Crear") }
            },
            dismissButton = {
                TextButton(enabled = !creating, onClick = { showCreateDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

// =====================================================
// US-005: CONSULTAR PLANTEL DE JUGADORES
// =====================================================

@OptIn(
    ExperimentalLayoutApi::class,
    ExperimentalMaterial3Api::class
)
@Composable
private fun RosterView(team: AcademyTeam?, canManageCoaches: Boolean, onBack: () -> Unit, onOpenMatches: () -> Unit) {
    val scope = rememberCoroutineScope()
    var players by remember(team) { mutableStateOf(emptyList<TeamPlayer>()) }
    var search by remember(team) { mutableStateOf("") }
    var loading by remember(team) { mutableStateOf(team != null) }
    var error by remember(team) { mutableStateOf<String?>(null) }
    var defaultsError by remember(team) { mutableStateOf<String?>(null) }
    var defaultsRevision by remember(team) { mutableIntStateOf(0) }

    LaunchedEffect(team, defaultsRevision) {
        if (team != null) {
            defaultsError = null
            try {
                RosterSportsRepository().ensureDefaults(
                    FirebaseFirestore.getInstance().collection("academias").document(team.academyId)
                        .collection("equipos").document(team.id)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                defaultsError = "No se pudieron preparar los dorsales: ${e.localizedMessage ?: "error de Firestore"}"
            }
        }
    }

    DisposableEffect(team) {
        if (team == null) {
            onDispose {}
        } else {
            val stopObserving = TeamRepository.observePlayers(
                team = team,
                onChanged = {
                    players = it
                    error = null
                    loading = false
                },
                onError = {
                    players = emptyList()
                    error = it
                    loading = false
                }
            )
            onDispose { stopObserving() }
        }
    }

    if (team == null) {
        Eyebrow("EQUIPO")
        SectionTitle("Plantel")
        Notice("Abre una categoría desde Equipos y categorías para consultar su plantel.", warning = true)
        SecondaryAction("Volver a equipos", onClick = onBack)
        return
    }

    Eyebrow("${team.name} · ${team.season.ifBlank { "TEMPORADA" }}".uppercase())
    val filteredPlayers = players.filter {
        search.isBlank() || it.name.contains(search.trim(), ignoreCase = true) ||
            it.detail.contains(search.trim(), ignoreCase = true)
    }
    SectionTitle("Plantel", "${players.size} jugadores")
    OutlinedTextField(
        value = search,
        onValueChange = { search = it },
        label = { Text("Buscar por nombre o posición") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    error?.let { Notice(it, warning = true) }
    defaultsError?.let {
        Notice(it, warning = true)
        TextButton(onClick = { defaultsRevision++ }) { Text("Reintentar dorsales") }
    }
    if (loading) {
        Body("Cargando plantel…")
    } else if (players.isEmpty() && error == null) {
        Notice("Esta categoría todavía no tiene jugadores registrados.")
    } else if (filteredPlayers.isEmpty()) {
        Notice("No hay jugadores que coincidan con la búsqueda.")
    } else {
        MockCard {
            filteredPlayers.forEachIndexed { index, player ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        PlayerRow(player.number, player.name, player.detail)
                    }
                    if (canManageCoaches) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    try {
                                        DemoRecruitmentRepository().unlinkPlayer(team, player.id)
                                        defaultsRevision++
                                    } catch (_: Exception) {}
                                }
                            }
                        ) {
                            Text("Desvincular", style = MaterialTheme.typography.labelSmall, color = Rose)
                        }
                    }
                }
                if (index < filteredPlayers.lastIndex) SoftDivider()
            }
        }
    }
    if (canManageCoaches) CoachManagementCard(team)
    DemoRecruitmentCard(team, canManageCoaches)
    SecondaryAction("Ver partidos de este equipo", onClick = onOpenMatches)
    SecondaryAction("Volver a equipos", onClick = onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoachManagementCard(team: AcademyTeam) {
    val scope = rememberCoroutineScope()
    val repository = remember { CoachManagementRepository() }
    var principal by remember(team) { mutableStateOf<String?>(null) }
    var managed by remember(team) { mutableStateOf(false) }
    var loading by remember(team) { mutableStateOf(true) }
    var coaches by remember(team) { mutableStateOf(emptyList<DirectoryCoach>()) }
    var directoryLoading by remember(team) { mutableStateOf(true) }
    var directoryError by remember(team) { mutableStateOf<String?>(null) }
    var directoryRevision by remember(team) { mutableStateOf(0) }
    var selectedCoach by remember(team) { mutableStateOf<String?>(null) }
    var expanded by remember(team) { mutableStateOf(false) }
    var busy by remember(team) { mutableStateOf(false) }
    var error by remember(team) { mutableStateOf<String?>(null) }
    var result by remember(team) { mutableStateOf<String?>(null) }
    var confirmRemove by remember(team) { mutableStateOf(false) }

    LaunchedEffect(team, directoryRevision) {
        directoryLoading = true
        directoryError = null
        try {
            coaches = repository.loadDirectory(team.academyId)
            if (coaches.none { it.uid == selectedCoach && it.eligible }) selectedCoach = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            coaches = emptyList()
            selectedCoach = null
            directoryError = "No se pudo cargar la lista de entrenadores: ${e.localizedMessage ?: "error de Firestore"}"
        } finally {
            directoryLoading = false
        }
    }

    DisposableEffect(team) {
        val listener = FirebaseFirestore.getInstance().collection("academias").document(team.academyId)
            .collection("equipos").document(team.id).addSnapshotListener { snapshot, failure ->
                loading = false
                if (failure != null || snapshot == null || !snapshot.exists()) {
                    managed = false
                    error = "No se pudo consultar la asignación: ${failure?.localizedMessage ?: "equipo no disponible"}"
                } else {
                    managed = snapshot.contains("entrenadorPrincipalUid")
                    principal = snapshot.getString("entrenadorPrincipalUid")
                }
            }
        onDispose { listener.remove() }
    }
    fun change(uid: String, activate: Boolean) {
        busy = true
        error = null
        result = null
        scope.launch {
            try {
                repository.changePrincipal(team, uid.trim(), activate)
                selectedCoach = null
                directoryRevision++
                result = if (activate) "Entrenador principal asignado." else "Asignación finalizada."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.localizedMessage ?: "No se pudo actualizar la asignación."
            } finally {
                busy = false
            }
        }
    }
    MockCard {
        SectionTitle("Entrenador principal")
        when {
            loading -> Body("Consultando asignación…")
            !managed -> Body("Este equipo requiere migración antes de gestionar su asignación desde la app.")
            principal == null -> {
                val eligible = coaches.filter { it.eligible }
                fun label(coach: DirectoryCoach): String {
                    val matching = eligible.filter { it.name.equals(coach.name, ignoreCase = true) }
                    return if (matching.size > 1) "${coach.name} (${matching.indexOf(coach) + 1})" else coach.name
                }
                Body("Selecciona un entrenador aprobado de esta academia.")
                when {
                    directoryLoading -> Body("Cargando entrenadores…")
                    directoryError != null -> Unit
                    eligible.isEmpty() -> Body("No hay entrenadores aprobados disponibles en el directorio.")
                    else -> {
                        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (!busy) expanded = it }) {
                            OutlinedTextField(
                                value = eligible.firstOrNull { it.uid == selectedCoach }?.let(::label).orEmpty(),
                                onValueChange = {}, readOnly = true, label = { Text("Entrenador") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth(), enabled = !busy
                            )
                            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                eligible.forEach { coach ->
                                    DropdownMenuItem(text = { Text(label(coach)) }, onClick = {
                                        selectedCoach = coach.uid
                                        expanded = false
                                    })
                                }
                            }
                        }
                        Button(enabled = !busy && selectedCoach != null,
                            onClick = { selectedCoach?.let { change(it, true) } }) {
                            Text(if (busy) "Guardando…" else "Asignar entrenador")
                        }
                    }
                }
            }
            else -> {
                Body(coaches.firstOrNull { it.uid == principal }?.name
                    ?: if (directoryLoading) "Consultando entrenador…" else "Entrenador asignado (nombre no disponible)")
                TextButton(enabled = !busy, onClick = { confirmRemove = true }) { Text("Finalizar asignación") }
            }
        }
        directoryError?.let {
            Notice(it, warning = true)
            TextButton(onClick = { directoryRevision++ }) { Text("Reintentar lista") }
        }
        error?.let { Notice(it, warning = true) }
        result?.let { Body(it) }
    }
    if (confirmRemove) {
        AlertDialog(onDismissRequest = { confirmRemove = false },
            title = { Text("Finalizar asignación") },
            text = { Text("El entrenador dejará de operar este equipo; se conservará el historial.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    principal?.let { change(it, false) }
                }) { Text("Finalizar") }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Volver") } })
    }
}

// =====================================================
// US-006: PERFIL DEL JUGADOR (PlayerProfileScreen)
// =====================================================

data class FullPlayerProfile(
    val uid: String = "",
    val nombreDeportivo: String = "Diego Torres",
    val posicion: String = "Defensa central",
    val dorsal: Int = 4,
    val categoria: String = "Sub-15 A · Los Cedros",
    val fechaNacimiento: String = "12 de febrero de 2011",
    val estaturaCm: Int = 168,
    val pesoKg: Int = 58,
    val pieDominante: String = "Derecho",
    val contactoEmail: String = "Visible solo para el equipo autorizado",
    val emergenciaNombre: String = "María Torres",
    val emergenciaParentesco: String = "Madre",
    val emergenciaTelefono: String = "••• ••• 482",
    val asistenciaPorcentaje: Int = 92,
    val partidosJugados: Int = 5,
    val goles: Int = 2,
    val membershipDocPath: String? = null
)

@Composable
fun PlayerProfileScreen() {
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }
    val scope = rememberCoroutineScope()

    var profile by remember { mutableStateOf(FullPlayerProfile()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var actionState by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }

    // Edit form fields
    var editNombre by remember { mutableStateOf("") }
    var editPosicion by remember { mutableStateOf("") }
    var editDorsal by remember { mutableStateOf("") }
    var editEstatura by remember { mutableStateOf("") }
    var editPeso by remember { mutableStateOf("") }
    var editPie by remember { mutableStateOf("") }
    var editEmergenciaNombre by remember { mutableStateOf("") }
    var editEmergenciaParentesco by remember { mutableStateOf("") }
    var editEmergenciaTelefono by remember { mutableStateOf("") }

    val currentUid = auth.currentUser?.uid.orEmpty().ifBlank { "cedros-09" }

    LaunchedEffect(revision, currentUid) {
        loading = true
        error = null
        try {
            // 1. Load perfilesJugadores
            val profDoc = firestore.collection("perfilesJugadores")
                .document(currentUid)
                .get(Source.SERVER).await()

            var sportsName = "Diego Torres"
            var pos = "Defensa central"
            var dor = 4
            var cat = "Sub-15 A · Los Cedros"
            val fechaNac = "12 de febrero de 2011"
            var est = 168
            var pes = 58
            var pie = "Derecho"
            var emailCont = "Visible solo para el equipo autorizado"
            var emergNombre = "María Torres"
            var emergParentesco = "Madre"
            var emergTel = "••• ••• 482"

            if (profDoc.exists()) {
                sportsName = profDoc.getString("nombreDeportivo") ?: sportsName
                pos = profDoc.getString("posicion") ?: pos
                dor = profDoc.getLong("dorsal")?.toInt() ?: dor
                cat = profDoc.getString("categoria") ?: cat

                val datosFisicos = profDoc.get("datosFisicos") as? Map<*, *>
                if (datosFisicos != null) {
                    est = (datosFisicos["estaturaCm"] as? Number)?.toInt() ?: est
                    pes = (datosFisicos["pesoKg"] as? Number)?.toInt() ?: pes
                    pie = datosFisicos["pieDominante"] as? String ?: pie
                }

                val contacto = profDoc.get("contacto") as? Map<*, *>
                if (contacto != null) {
                    emailCont = contacto["email"] as? String ?: emailCont
                }

                val emergencia = profDoc.get("emergencia") as? Map<*, *>
                if (emergencia != null) {
                    emergNombre = emergencia["nombre"] as? String ?: emergNombre
                    emergParentesco = emergencia["parentesco"] as? String ?: emergParentesco
                    emergTel = emergencia["telefono"] as? String ?: emergTel
                }
            } else {
                // Fallback to user account info if present
                val userDoc = firestore.collection("usuarios").document(currentUid).get(Source.SERVER).await()
                if (userDoc.exists()) {
                    val n = userDoc.getString("nombre") ?: ""
                    val a = userDoc.getString("apellidos") ?: ""
                    val full = "$n $a".trim()
                    if (full.isNotBlank()) sportsName = full
                }
            }

            // 2. Query attendance percentage
            val asistDocs = firestore.collectionGroup("asistencias")
                .get(Source.SERVER).await().documents
                .filter { doc ->
                    val jUid = doc.getString("jugadorUid")
                    val mId = doc.getString("membresiaId")
                    jUid == currentUid || mId == currentUid || jUid == "cedros-09" || mId == "cedros-09"
                }

            val totalAsist = asistDocs.size
            val presAsist = asistDocs.count { (it.getString("estado") ?: "").equals("Presente", ignoreCase = true) }
            val asistPct = if (totalAsist > 0) (presAsist * 100) / totalAsist else 92

            profile = FullPlayerProfile(
                uid = currentUid,
                nombreDeportivo = sportsName,
                posicion = pos,
                dorsal = dor,
                categoria = cat,
                fechaNacimiento = fechaNac,
                estaturaCm = est,
                pesoKg = pes,
                pieDominante = pie,
                contactoEmail = emailCont,
                emergenciaNombre = emergNombre,
                emergenciaParentesco = emergParentesco,
                emergenciaTelefono = emergTel,
                asistenciaPorcentaje = asistPct,
                partidosJugados = if (totalAsist > 0) totalAsist else 5,
                goles = 2
            )

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Error al cargar ficha deportiva: ${e.localizedMessage ?: "error de Firestore"}"
        } finally {
            loading = false
        }
    }

    MockCard(containerColor = Forest) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Avatar(
                initials = profile.nombreDeportivo.take(2).uppercase(),
                background = Color.White
            )

            Column {
                Eyebrow(
                    profile.categoria.uppercase(),
                    Color.White.copy(alpha = .75f)
                )

                Text(
                    profile.nombreDeportivo,
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Body(
                    "${profile.posicion}  ·  #${profile.dorsal}",
                    Color.White.copy(alpha = .8f)
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(26.dp)
        ) {
            Metric("${profile.asistenciaPorcentaje}%", "asistencia")
            Metric("${profile.partidosJugados}", "partidos")
            Metric("${profile.goles}", "goles")
        }
    }

    actionState?.let { Notice(it) }
    error?.let { Notice(it, warning = true) }

    SectionTitle("Ficha deportiva", "Editar")

    MockCard {
        PlayerRow(
            "↗",
            "Datos físicos",
            "${(profile.estaturaCm.toDouble() / 100.0)} m · ${profile.pesoKg} kg · Pie ${profile.pieDominante}"
        )

        SoftDivider()

        PlayerRow(
            "◎",
            "Fecha de nacimiento",
            profile.fechaNacimiento
        )

        SoftDivider()

        PlayerRow(
            "☎",
            "Contacto",
            profile.contactoEmail
        )

        SoftDivider()

        PlayerRow(
            "SOS",
            "Emergencia",
            "${profile.emergenciaNombre} · ${profile.emergenciaParentesco} · ${profile.emergenciaTelefono}"
        )
    }

    Notice(
        "La información sensible solo es visible para el entrenador, el jugador y su apoderado."
    )

    SecondaryAction("Editar ficha deportiva", onClick = {
        editNombre = profile.nombreDeportivo
        editPosicion = profile.posicion
        editDorsal = profile.dorsal.toString()
        editEstatura = profile.estaturaCm.toString()
        editPeso = profile.pesoKg.toString()
        editPie = profile.pieDominante
        editEmergenciaNombre = profile.emergenciaNombre
        editEmergenciaParentesco = profile.emergenciaParentesco
        editEmergenciaTelefono = profile.emergenciaTelefono
        showEditDialog = true
    })

    SectionTitle("Participación reciente")

    MockCard {
        PlayerRow(
            "12",
            "Entrenamiento",
            "Presente · 15 sep",
            "Presente"
        )

        PlayerRow(
            "09",
            "Entrenamiento",
            "Presente · 12 sep",
            "Presente"
        )

        PlayerRow(
            "05",
            "Fecha 5 vs. San Borja",
            "1 gol · 1 asistencia"
        )
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { if (!saving) showEditDialog = false },
            title = { Text("Editar ficha deportiva") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editNombre,
                        onValueChange = { editNombre = it },
                        label = { Text("Nombre deportivo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPosicion,
                        onValueChange = { editPosicion = it },
                        label = { Text("Posición (ej. Defensa central, Delantero)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editDorsal,
                        onValueChange = { editDorsal = it },
                        label = { Text("Número de camiseta (1-99)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editEstatura,
                            onValueChange = { editEstatura = it },
                            label = { Text("Estatura (cm)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editPeso,
                            onValueChange = { editPeso = it },
                            label = { Text("Peso (kg)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = editPie,
                        onValueChange = { editPie = it },
                        label = { Text("Pie dominante") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Contacto de emergencia", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = editEmergenciaNombre,
                        onValueChange = { editEmergenciaNombre = it },
                        label = { Text("Nombre de contacto") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editEmergenciaParentesco,
                        onValueChange = { editEmergenciaParentesco = it },
                        label = { Text("Parentesco (ej. Madre, Padre)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editEmergenciaTelefono,
                        onValueChange = { editEmergenciaTelefono = it },
                        label = { Text("Teléfono de emergencia") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving && editNombre.isNotBlank() && editPosicion.isNotBlank(),
                    onClick = {
                        saving = true
                        scope.launch {
                            try {
                                val docData = mapOf(
                                    "jugadorUid" to currentUid,
                                    "nombreDeportivo" to editNombre.trim(),
                                    "posicion" to editPosicion.trim(),
                                    "dorsal" to (editDorsal.toIntOrNull() ?: profile.dorsal),
                                    "categoria" to profile.categoria,
                                    "datosFisicos" to mapOf(
                                        "estaturaCm" to (editEstatura.toIntOrNull() ?: profile.estaturaCm),
                                        "pesoKg" to (editPeso.toIntOrNull() ?: profile.pesoKg),
                                        "pieDominante" to editPie.trim()
                                    ),
                                    "emergencia" to mapOf(
                                        "nombre" to editEmergenciaNombre.trim(),
                                        "parentesco" to editEmergenciaParentesco.trim(),
                                        "telefono" to editEmergenciaTelefono.trim()
                                    )
                                )
                                firestore.collection("perfilesJugadores")
                                    .document(currentUid)
                                    .set(docData, SetOptions.merge())
                                    .await()

                                actionState = "Ficha deportiva actualizada en Firestore."
                                showEditDialog = false
                                revision++
                            } catch (e: Exception) {
                                actionState = "Error al guardar ficha: ${e.localizedMessage}"
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) { Text(if (saving) "Guardando…" else "Guardar") }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { showEditDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

// Legacy alias for compatibility
@Composable
fun PlayerProfileView() {
    PlayerProfileScreen()
}

// =====================================================
// US-007: MENSUALIDADES SIMULADAS (MonthlyDuesScreen)
// =====================================================

private fun formatTimestampDate(timestamp: Timestamp?): String {
    if (timestamp == null) return ""
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH)
    return sdf.format(timestamp.toDate())
}

data class FirestoreMonthlyDue(
    val id: String,
    val jugadorUid: String,
    val equipoId: String,
    val periodo: String,
    val estado: String,
    val venceEn: Timestamp?,
    val pagadoEn: Timestamp?,
    val creadoPor: String = "",
    val creadoEn: Timestamp? = null,
    val playerName: String = "Deportista"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyDuesScreen() {
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }
    val scope = rememberCoroutineScope()

    var duesList by remember { mutableStateOf<List<FirestoreMonthlyDue>>(emptyList()) }
    var selectedFilter by remember { mutableStateOf("Todas") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var actionState by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    // Create dialog state
    var newJugadorUid by remember { mutableStateOf("") }
    var selectedPlayerName by remember { mutableStateOf("") }
    var expandedPlayerDropdown by remember { mutableStateOf(false) }
    var registeredPlayers by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var newEquipoId by remember { mutableStateOf("los-cedros") }
    var newPeriodo by remember { mutableStateOf("2026-11") }
    var newEstado by remember { mutableStateOf("Pendiente") }
    var creating by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }

    val currentAcademy = FirebaseMatchManager.DEMO_ACADEMY_ID

    LaunchedEffect(Unit) {
        try {
            val usersSnapshot = firestore.collection("usuarios")
                .whereEqualTo("rol", "Jugador")
                .get().await()
            val list = mutableListOf<Pair<String, String>>()
            for (doc in usersSnapshot.documents) {
                val pDoc = firestore.collection("perfilesJugadores").document(doc.id).get().await()
                val name = pDoc.getString("nombreDeportivo")
                    ?: listOfNotNull(doc.getString("nombre"), doc.getString("apellidos")).joinToString(" ").trim()
                    .ifBlank { doc.getString("email") ?: "Jugador (${doc.id.take(8)})" }
                list.add(doc.id to name)
            }
            if (list.isEmpty()) {
                list.addAll(
                    listOf(
                        "cedros-04" to "Diego Torres",
                        "cedros-08" to "Andrés Flores",
                        "cedros-09" to "Thiago Ramos",
                        "cedros-10" to "Nicolás Paredes",
                        "cedros-11" to "Gabriel Soto",
                        "cedros-15" to "Bruno León"
                    )
                )
            }
            registeredPlayers = list.sortedBy { it.second.lowercase() }
        } catch (_: Exception) {
            registeredPlayers = listOf(
                "cedros-04" to "Diego Torres",
                "cedros-08" to "Andrés Flores",
                "cedros-09" to "Thiago Ramos",
                "cedros-10" to "Nicolás Paredes",
                "cedros-11" to "Gabriel Soto",
                "cedros-15" to "Bruno León"
            )
        }
    }

    DisposableEffect(revision, currentAcademy) {
        loading = true
        error = null

        val listener = firestore.collection("academias")
            .document(currentAcademy)
            .collection("mensualidades")
            .addSnapshotListener { snapshot, failure ->
                loading = false
                if (failure != null) {
                    error = "No se pudieron cargar las mensualidades: ${failure.localizedMessage}"
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                val items = snapshot.documents.map { doc ->
                    FirestoreMonthlyDue(
                        id = doc.id,
                        jugadorUid = doc.getString("jugadorUid") ?: "",
                        equipoId = doc.getString("equipoId") ?: "los-cedros",
                        periodo = doc.getString("periodo") ?: "General",
                        estado = doc.getString("estado") ?: "Pendiente",
                        venceEn = doc.getTimestamp("venceEn"),
                        pagadoEn = doc.getTimestamp("pagadoEn"),
                        creadoPor = doc.getString("creadoPor") ?: "",
                        creadoEn = doc.getTimestamp("creadoEn")
                    )
                }.sortedByDescending { it.periodo }

                // Asynchronously resolve player names
                scope.launch {
                    val resolvedItems = items.map { due ->
                        val pDoc = firestore.collection("perfilesJugadores").document(due.jugadorUid).get().await()
                        val uDoc = firestore.collection("usuarios").document(due.jugadorUid).get().await()
                        val name = pDoc.getString("nombreDeportivo")
                            ?: listOfNotNull(uDoc.getString("nombre"), uDoc.getString("apellidos")).joinToString(" ").ifBlank {
                                when (due.jugadorUid) {
                                    "cedros-04" -> "Diego Torres"
                                    "cedros-08" -> "Andrés Flores"
                                    "cedros-09" -> "Thiago Ramos"
                                    "cedros-10" -> "Nicolás Paredes"
                                    "cedros-11" -> "Gabriel Soto"
                                    "cedros-15" -> "Bruno León"
                                    else -> "Deportista (${due.jugadorUid.take(8)})"
                                }
                            }
                        due.copy(playerName = name)
                    }
                    duesList = resolvedItems
                }
            }

        onDispose { listener.remove() }
    }

    fun updateDueStatus(due: FirestoreMonthlyDue, newStatus: String) {
        scope.launch {
            actionState = "Actualizando mensualidad…"
            try {
                val adminUid = auth.currentUser?.uid ?: "admin"
                val updateMap = hashMapOf<String, Any?>(
                    "jugadorUid" to due.jugadorUid,
                    "equipoId" to due.equipoId,
                    "periodo" to due.periodo,
                    "estado" to newStatus,
                    "simulado" to true,
                    "venceEn" to (due.venceEn ?: Timestamp.now()),
                    "pagadoEn" to if (newStatus == "Al día") Timestamp.now() else null,
                    "editadoPor" to adminUid,
                    "editadoEn" to Timestamp.now()
                )
                if (due.creadoPor.isNotBlank()) updateMap["creadoPor"] = due.creadoPor
                if (due.creadoEn != null) updateMap["creadoEn"] = due.creadoEn

                firestore.collection("academias")
                    .document(currentAcademy)
                    .collection("mensualidades")
                    .document(due.id)
                    .set(updateMap, SetOptions.merge())
                    .await()

                actionState = "Mensualidad de ${due.playerName} actualizada a '$newStatus'."
            } catch (e: Exception) {
                actionState = "Error al actualizar mensualidad: ${e.localizedMessage}"
            }
        }
    }

    val alDiaCount = duesList.count { it.estado == "Al día" }
    val pendienteCount = duesList.count { it.estado == "Pendiente" }
    val vencidaCount = duesList.count { it.estado == "Vencida" }

    val filteredList = duesList.filter {
        selectedFilter == "Todas" || it.estado.equals(selectedFilter, ignoreCase = true)
    }

    Eyebrow("ADMINISTRACIÓN · FIRESTORE")
    SectionTitle("Mensualidades", "Gestión de pagos")

    Notice("Consulta y gestiona en tiempo real las mensualidades (Al día, Pendiente, Vencida) registradas en Firestore.")

    actionState?.let { Notice(it) }
    error?.let { Notice(it, warning = true) }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MockCard(modifier = Modifier.weight(1f)) {
            Metric("$alDiaCount", "al día")
        }
        MockCard(modifier = Modifier.weight(1f)) {
            Metric("$pendienteCount", "pendientes")
        }
        MockCard(modifier = Modifier.weight(1f)) {
            Metric("$vencidaCount", "vencidas")
        }
    }

    // Filter Chips
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        listOf("Todas", "Al día", "Pendiente", "Vencida").forEach { filter ->
            FilterChip(
                selected = selectedFilter == filter,
                onClick = { selectedFilter = filter },
                label = { Text(filter) }
            )
        }
    }

    when {
        loading -> Body("Cargando mensualidades desde Firestore…")
        duesList.isEmpty() -> Notice("No hay mensualidades registradas en Firestore.")
        filteredList.isEmpty() -> Notice("No hay mensualidades con estado '$selectedFilter'.")
        else -> MockCard {
            filteredList.forEachIndexed { index, due ->
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(due.playerName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Body("Periodo ${due.periodo} · Equipo: ${due.equipoId}")
                            if (due.venceEn != null) {
                                Body("Vence: ${formatTimestampDate(due.venceEn)}")
                            }
                        }
                        Badge(due.estado, color = toneForState(due.estado))
                    }

                    // Action buttons to manage status
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (due.estado != "Al día") {
                            Button(
                                onClick = { updateDueStatus(due, "Al día") },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Forest)
                            ) {
                                Text("Al día", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (due.estado != "Pendiente") {
                            OutlinedButton(
                                onClick = { updateDueStatus(due, "Pendiente") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Pendiente", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (due.estado != "Vencida") {
                            OutlinedButton(
                                onClick = { updateDueStatus(due, "Vencida") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Vencida", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                if (index < filteredList.lastIndex) SoftDivider()
            }
        }
    }

    com.example.sportprog3.presentation.components.PrimaryAction(
        text = "＋ Registrar mensualidad",
        onClick = {
            val first = registeredPlayers.firstOrNull()
            newJugadorUid = first?.first ?: "cedros-04"
            selectedPlayerName = first?.second ?: "Diego Torres"
            newEquipoId = "los-cedros"
            newPeriodo = "2026-11"
            newEstado = "Pendiente"
            showCreateDialog = true
        }
    )

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { if (!creating) showCreateDialog = false },
            title = { Text("Registrar mensualidad") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Selecciona el deportista / jugador", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    ExposedDropdownMenuBox(
                        expanded = expandedPlayerDropdown,
                        onExpandedChange = { if (!creating) expandedPlayerDropdown = it }
                    ) {
                        OutlinedTextField(
                            value = selectedPlayerName.ifBlank { "Selecciona un jugador" },
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Nombre completo del jugador") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expandedPlayerDropdown) },
                            modifier = Modifier.menuAnchor().fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        )
                        ExposedDropdownMenu(
                            expanded = expandedPlayerDropdown,
                            onDismissRequest = { expandedPlayerDropdown = false }
                        ) {
                            registeredPlayers.forEach { (uid, name) ->
                                DropdownMenuItem(
                                    text = { Text(name, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        selectedPlayerName = name
                                        newJugadorUid = uid
                                        expandedPlayerDropdown = false
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newEquipoId,
                        onValueChange = { newEquipoId = it },
                        label = { Text("ID del equipo (ej. los-cedros)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPeriodo,
                        onValueChange = { newPeriodo = it },
                        label = { Text("Periodo (YYYY-MM)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Estado inicial", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Al día", "Pendiente", "Vencida").forEach { st ->
                            FilterChip(
                                selected = newEstado == st,
                                onClick = { newEstado = st },
                                label = { Text(st) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !creating && newJugadorUid.isNotBlank() && newPeriodo.matches(Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")),
                    onClick = {
                        creating = true
                        scope.launch {
                            try {
                                val adminUid = auth.currentUser?.uid ?: "admin"
                                val docId = "jugador-${newPeriodo}-${newJugadorUid.takeLast(4)}"
                                val docData = hashMapOf<String, Any?>(
                                    "jugadorUid" to newJugadorUid.trim(),
                                    "equipoId" to newEquipoId.trim(),
                                    "periodo" to newPeriodo.trim(),
                                    "estado" to newEstado,
                                    "simulado" to true,
                                    "venceEn" to Timestamp.now(),
                                    "pagadoEn" to if (newEstado == "Al día") Timestamp.now() else null,
                                    "creadoPor" to adminUid,
                                    "creadoEn" to Timestamp.now(),
                                    "editadoPor" to adminUid,
                                    "editadoEn" to Timestamp.now()
                                )

                                firestore.collection("academias")
                                    .document(currentAcademy)
                                    .collection("mensualidades")
                                    .document(docId)
                                    .set(docData)
                                    .await()

                                actionState = "Mensualidad $newPeriodo registrada correctamente."
                                showCreateDialog = false
                                revision++
                            } catch (e: Exception) {
                                actionState = "Error al crear mensualidad: ${e.localizedMessage}"
                            } finally {
                                creating = false
                            }
                        }
                    }
                ) { Text(if (creating) "Guardando…" else "Registrar") }
            },
            dismissButton = {
                TextButton(enabled = !creating, onClick = { showCreateDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

// Legacy alias for compatibility
@Composable
fun DuesView() {
    MonthlyDuesScreen()
}
