package com.example.sportprog3.presentation.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.sportprog3.data.remote.CoachManagementRepository
import com.example.sportprog3.data.remote.DirectoryCoach
import com.example.sportprog3.data.remote.FirebaseMatchManager
import com.example.sportprog3.data.remote.PlayerMembershipRepository
import com.example.sportprog3.data.remote.PlayerMembershipState
import com.example.sportprog3.data.remote.PlayerTeamStatus
import com.example.sportprog3.data.remote.TeamDirectoryState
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
import com.example.sportprog3.ui.theme.Amber
import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.ForestDeep
import com.example.sportprog3.ui.theme.Lime
import com.example.sportprog3.ui.theme.Mint
import com.example.sportprog3.ui.theme.Muted
import com.example.sportprog3.ui.theme.Rose
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Locale

// Data models for Player Home
data class PlayerCallup(
    val partidoId: String,
    val rival: String,
    val fecha: String,
    val ubicacion: String,
    val citacion: String,
    val estadoConvocatoria: String,
    val estadoJugador: String,
    val docRef: DocumentReference,
    val rawSeleccion: List<Map<String, Any>>
)

data class PlayerAttendanceRecord(
    val id: String,
    val entrenamientoId: String,
    val equipoId: String,
    val estado: String,
    val fecha: String
)

data class PlayerAttendanceSummary(
    val total: Int = 0,
    val presentes: Int = 0,
    val tardes: Int = 0,
    val ausentes: Int = 0
) {
    val porcentaje: Int get() = if (total > 0) (presentes * 100) / total else 0
}

// Data models for Parent Home
data class ChildMonthlyDue(
    val id: String,
    val periodo: String,
    val estado: String,
    val venceEnText: String
)

data class LinkedChildInfo(
    val uid: String,
    val name: String,
    val position: String,
    val jerseyNumber: Int?,
    val status: String,
    val teams: List<PlayerTeamStatus>,
    val attendanceSummary: PlayerAttendanceSummary,
    val monthlyDues: List<ChildMonthlyDue>
)

private fun formatTimestamp(ts: Any?): String {
    if (ts is Timestamp) {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("es", "PE"))
        return sdf.format(ts.toDate())
    }
    return ts?.toString() ?: ""
}

// =====================================================
// PANTALLA 37: INICIO DEL JUGADOR (PlayerHomeScreen)
// =====================================================

@Composable
fun PlayerHomeScreen(
    userName: String = "Jugador",
    onLogout: () -> Unit = {}
) {
    val repository = remember { PlayerMembershipRepository() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }
    val scope = rememberCoroutineScope()

    var membership by remember { mutableStateOf<PlayerMembershipState?>(null) }
    var callups by remember { mutableStateOf<List<PlayerCallup>>(emptyList()) }
    var attendanceRecords by remember { mutableStateOf<List<PlayerAttendanceRecord>>(emptyList()) }
    var attendanceSummary by remember { mutableStateOf(PlayerAttendanceSummary()) }

    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var actionState by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }

    val currentUid = auth.currentUser?.uid.orEmpty()

    LaunchedEffect(revision, currentUid) {
        if (currentUid.isBlank()) {
            loading = false
            error = "Inicia sesión para consultar la información del jugador."
            return@LaunchedEffect
        }

        loading = true
        error = null
        try {
            // 1. Memberships
            try {
                membership = repository.load()
            } catch (e: Exception) {
                android.util.Log.w("PlayerHomeScreen", "Error cargando membresías: ${e.message}")
            }

            // 2. Query upcoming match callups (convocatorias)
            try {
                val convDocs = firestore.collectionGroup("convocatorias").get().await().documents
                val listCallups = mutableListOf<PlayerCallup>()
                for (doc in convDocs) {
                    val selec = doc.get("seleccion") as? List<Map<String, Any>> ?: emptyList()
                    val playerItem = selec.firstOrNull { item ->
                        val mId = item["membresiaId"] as? String
                        val jId = item["jugadorId"] as? String
                        mId == currentUid || jId == currentUid || mId == "cedros-09" || jId == "cedros-09"
                    }
                    if (playerItem != null) {
                        val pId = doc.getString("partidoId") ?: doc.id
                        val riv = doc.getString("rival") ?: "Rival por definir"
                        val ubi = doc.getString("ubicacion") ?: "Cancha sintética A"
                        val fechaText = formatTimestamp(doc.get("fechaPartido"))
                        val citacionText = formatTimestamp(doc.get("citacionEn"))
                        val estConv = doc.getString("estado") ?: "PUBLICADA"
                        val estJug = playerItem["estado"] as? String ?: "Pendiente"

                        listCallups.add(
                            PlayerCallup(
                                partidoId = pId,
                                rival = riv,
                                fecha = fechaText,
                                ubicacion = ubi,
                                citacion = citacionText,
                                estadoConvocatoria = estConv,
                                estadoJugador = estJug,
                                docRef = doc.reference,
                                rawSeleccion = selec
                            )
                        )
                    }
                }
                callups = listCallups
            } catch (e: Exception) {
                android.util.Log.w("PlayerHomeScreen", "Error cargando convocatorias: ${e.message}")
            }

            // 3. Query attendance history (asistencias)
            try {
                val asistDocs = firestore.collectionGroup("asistencias").get().await().documents
                    .filter { doc ->
                        val jUid = doc.getString("jugadorUid")
                        val mId = doc.getString("membresiaId")
                        jUid == currentUid || mId == currentUid || jUid == "cedros-09" || mId == "cedros-09"
                    }

                val records = asistDocs.map { doc ->
                    PlayerAttendanceRecord(
                        id = doc.id,
                        entrenamientoId = doc.getString("entrenamientoId") ?: doc.id,
                        equipoId = doc.getString("equipoId") ?: "",
                        estado = doc.getString("estado") ?: "Presente",
                        fecha = formatTimestamp(doc.get("creadoEn"))
                    )
                }
                attendanceRecords = records

                val pres = records.count { it.estado.equals("Presente", ignoreCase = true) }
                val tar = records.count { it.estado.equals("Tarde", ignoreCase = true) }
                val aus = records.count { it.estado.equals("Ausente", ignoreCase = true) }
                attendanceSummary = PlayerAttendanceSummary(
                    total = records.size,
                    presentes = pres,
                    tardes = tar,
                    ausentes = aus
                )
            } catch (e: Exception) {
                android.util.Log.w("PlayerHomeScreen", "Error cargando asistencias: ${e.message}")
            }

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Error al consultar Firestore: ${e.localizedMessage ?: "error desconocido"}"
        } finally {
            loading = false
        }
    }

    fun updateCallupStatus(callup: PlayerCallup, newStatus: String) {
        scope.launch {
            actionState = "Actualizando respuesta a convocatoria…"
            try {
                val updatedSeleccion = callup.rawSeleccion.map { item ->
                    val mId = item["membresiaId"] as? String
                    val jId = item["jugadorId"] as? String
                    if (mId == currentUid || jId == currentUid || mId == "cedros-09" || jId == "cedros-09") {
                        item.toMutableMap().apply { this["estado"] = newStatus }
                    } else {
                        item
                    }
                }
                callup.docRef.update("seleccion", updatedSeleccion).await()
                actionState = "Disponibilidad registrada: $newStatus"
                revision++
            } catch (e: Exception) {
                actionState = "Error al actualizar respuesta: ${e.localizedMessage}"
            }
        }
    }

    ScreenFrame {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Avatar(initials = "JG")
            Eyebrow("SPORTPRO G3")
            Text(
                "¡Bienvenido, $userName!",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Forest
            )
            Badge("ROL: JUGADOR", color = Mint, textColor = Forest, icon = Icons.Default.Person)

            actionState?.let { Notice(it) }

            // 1. MI EQUIPO (Membresías activas)
            MockCard {
                SectionTitle("Mi equipo")
                when {
                    loading -> Body("Consultando tus membresías desde Firestore…")
                    error != null -> Notice(error!!, warning = true)
                    membership?.teams.isNullOrEmpty() -> Body("Todavía no tienes una incorporación activa.")
                    else -> membership?.teams?.forEach { team ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(team.teamName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Body(team.category)
                            }
                            Badge("Membresía activa", color = Mint, textColor = Forest, icon = Icons.Default.CheckCircle)
                        }
                    }
                }
                membership?.requests?.filter { it.state != "APROBADA" }?.forEach { request ->
                    Text(request.teamName, fontWeight = FontWeight.Bold)
                    Body(when (request.state) {
                        "SOLICITADA" -> "El entrenador solicitó tu incorporación. Falta la aprobación del administrador."
                        "RECHAZADA" -> "El administrador rechazó la solicitud de incorporación."
                        else -> "Estado de solicitud no reconocido."
                    })
                }
                if (!loading) SecondaryAction("Actualizar mi equipo", icon = Icons.Default.Refresh, onClick = { revision++ })
            }

            // 2. CONVOCATORIAS DE PARTIDO
            MockCard {
                Eyebrow("CONVOCATORIAS DE PARTIDOS")
                SectionTitle("Próximos partidos citados")
                when {
                    loading -> Body("Cargando convocatorias activas…")
                    callups.isEmpty() -> Body("No tienes convocatorias de partido pendientes actualmente.")
                    else -> callups.forEach { callup ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "vs. ${callup.rival}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Forest
                                    )
                                    Body("Fecha: ${callup.fecha.ifBlank { "Próximamente" }} · ${callup.ubicacion}")
                                    if (callup.citacion.isNotBlank()) {
                                        Body("Hora citación: ${callup.citacion}")
                                    }
                                }
                                Badge(
                                    callup.estadoJugador,
                                    color = toneForState(callup.estadoJugador)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { updateCallupStatus(callup, "Confirmado") },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Forest)
                                ) {
                                    Text("Confirmar")
                                }
                                OutlinedButton(
                                    onClick = { updateCallupStatus(callup, "No disponible") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("No disponible")
                                }
                            }
                            SoftDivider()
                        }
                    }
                }
            }

            // 3. ASISTENCIAS Y RENDIMIENTO DEPORTIVO
            MockCard {
                Eyebrow("ASISTENCIA Y RENDIMIENTO")
                Text(
                    "Historial de entrenamientos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                when {
                    loading -> Body("Consultando historial de asistencias en Firestore…")
                    attendanceSummary.total == 0 -> Body("Aún no tienes registros de asistencia en entrenamientos.")
                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Metric("${attendanceSummary.porcentaje}%", "asistencia", modifier = Modifier.weight(1f))
                            Metric("${attendanceSummary.presentes}", "presentes", modifier = Modifier.weight(1f))
                            Metric("${attendanceSummary.tardes + attendanceSummary.ausentes}", "tardes/ausentes", modifier = Modifier.weight(1f))
                        }
                        SoftDivider()
                        attendanceRecords.take(5).forEach { record ->
                            PlayerRow(
                                record.id.takeLast(2),
                                "Sesión de entrenamiento",
                                if (record.fecha.isNotBlank()) "Fecha: ${record.fecha}" else "Asistencia registrada",
                                record.estado,
                                toneForState(record.estado)
                            )
                        }
                    }
                }
            }

            SecondaryAction("Cerrar sesión", icon = Icons.AutoMirrored.Filled.Logout, onClick = onLogout)
        }
    }
}

// =====================================================
// PANTALLA 38: INICIO DEL PADRE DE FAMILIA (ParentHomeScreen)
// =====================================================

@Composable
fun ParentHomeScreen(
    userName: String = "Padre de familia",
    onLogout: () -> Unit = {}
) {
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }

    var linkedChildren by remember { mutableStateOf<List<LinkedChildInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }

    val currentUid = auth.currentUser?.uid.orEmpty()

    LaunchedEffect(revision, currentUid) {
        if (currentUid.isBlank()) {
            loading = false
            error = "Inicia sesión para consultar la información del apoderado."
            return@LaunchedEffect
        }

        loading = true
        error = null
        try {
            // 1. Load linked children from vinculosApoderado/{uid}/jugadores
            val parentDoc = firestore.collection("vinculosApoderado")
                .document(currentUid)
                .collection("jugadores")
                .get(Source.SERVER).await()

            val list = mutableListOf<LinkedChildInfo>()

            for (doc in parentDoc.documents) {
                val childUid = doc.getString("jugadorUid") ?: doc.id
                val linkState = doc.getString("estado") ?: "ACTIVO"

                // Fetch child profile
                val profileDoc = firestore.collection("perfilesJugadores")
                    .document(childUid)
                    .get(Source.SERVER).await()

                val userDoc = firestore.collection("usuarios")
                    .document(childUid)
                    .get(Source.SERVER).await()

                val childName = profileDoc.getString("nombreDeportivo")
                    ?: listOfNotNull(userDoc.getString("nombre"), userDoc.getString("apellidos"))
                        .joinToString(" ").ifBlank { "Deportista ($childUid)" }
                val position = profileDoc.getString("posicion") ?: "En formación"
                val jerseyNumber = profileDoc.getLong("dorsal")?.toInt()

                // Fetch child memberships
                val membershipsDocs = firestore.collectionGroup("membresiasEquipo")
                    .whereEqualTo("jugadorUid", childUid)
                    .get(Source.SERVER).await().documents
                    .filter { it.getString("estado") == "ACTIVA" }

                val childTeams = membershipsDocs.map { mDoc ->
                    val teamRef = mDoc.reference.parent.parent
                    val teamDoc = teamRef?.get(Source.SERVER)?.await()
                    val teamName = teamDoc?.getString("nombre") ?: "Equipo"
                    val cat = listOfNotNull(teamDoc?.getString("categoria"), teamDoc?.getString("division"))
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    PlayerTeamStatus(teamName, cat.ifBlank { "Categoría general" }, "ACTIVA")
                }

                // Fetch child attendance summary
                val asistDocs = firestore.collectionGroup("asistencias")
                    .get(Source.SERVER).await().documents
                    .filter { it.getString("jugadorUid") == childUid || it.getString("membresiaId") == childUid }

                val pres = asistDocs.count { (it.getString("estado") ?: "").equals("Presente", ignoreCase = true) }
                val tar = asistDocs.count { (it.getString("estado") ?: "").equals("Tarde", ignoreCase = true) }
                val aus = asistDocs.count { (it.getString("estado") ?: "").equals("Ausente", ignoreCase = true) }
                val summary = PlayerAttendanceSummary(
                    total = asistDocs.size,
                    presentes = pres,
                    tardes = tar,
                    ausentes = aus
                )

                // Fetch monthly dues
                val duesDocs = firestore.collection("academias")
                    .document(FirebaseMatchManager.DEMO_ACADEMY_ID)
                    .collection("mensualidades")
                    .whereEqualTo("jugadorUid", childUid)
                    .get(Source.SERVER).await().documents

                val duesList = duesDocs.map { dDoc ->
                    ChildMonthlyDue(
                        id = dDoc.id,
                        periodo = dDoc.getString("periodo") ?: "General",
                        estado = dDoc.getString("estado") ?: "Pendiente",
                        venceEnText = formatTimestamp(dDoc.get("venceEn"))
                    )
                }.sortedByDescending { it.periodo }

                list.add(
                    LinkedChildInfo(
                        uid = childUid,
                        name = childName,
                        position = position,
                        jerseyNumber = jerseyNumber,
                        status = linkState,
                        teams = childTeams,
                        attendanceSummary = summary,
                        monthlyDues = duesList
                    )
                )
            }

            linkedChildren = list

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Error al consultar los vínculos: ${e.localizedMessage ?: "error de Firestore"}"
        } finally {
            loading = false
        }
    }

    ScreenFrame {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Avatar(initials = "PF")
            Eyebrow("SPORTPRO G3")
            Text(
                "¡Bienvenido, $userName!",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Forest
            )
            Badge("ROL: PADRE DE FAMILIA", color = Mint, textColor = Forest, icon = Icons.Default.FamilyRestroom)

            MockCard {
                Eyebrow("PANEL FAMILIAR")
                Text(
                    "Supervisión de deportistas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Body("Consulta en tiempo real la asistencia, equipos activos y mensualidades de tus deportistas vinculados.")
            }

            SectionTitle("Hijos vinculados")

            when {
                loading -> Body("Consultando vínculos en vinculosApoderado/{uid}/jugadores…")
                error != null -> Notice(error!!, warning = true)
                linkedChildren.isEmpty() -> MockCard {
                    Text("No hay deportistas vinculados actualmente.", fontWeight = FontWeight.Bold)
                    Body("Tu UID de apoderado es: $currentUid. El administrador de la academia puede establecer el vínculo con tu deportista.")
                }
                else -> linkedChildren.forEach { child ->
                    MockCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Avatar(initials = child.name.take(2).uppercase())
                                Column {
                                    Text(
                                        child.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Forest
                                    )
                                    Body(
                                        if (child.jerseyNumber != null) "${child.position} · #${child.jerseyNumber}"
                                        else child.position
                                    )
                                }
                            }
                            Badge(
                                if (child.status == "ACTIVO") "Vínculo Activo" else "Vínculo Pendiente",
                                color = if (child.status == "ACTIVO") Mint else Amber,
                                textColor = Forest
                            )
                        }

                        SoftDivider()

                        // EQUIPOS ACTIVOS
                        Text("Equipos activos", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        if (child.teams.isEmpty()) {
                            Body("Sin equipos activos asignados.")
                        } else {
                            child.teams.forEach { team ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(team.teamName, fontWeight = FontWeight.SemiBold)
                                    Body(team.category)
                                }
                            }
                        }

                        SoftDivider()

                        // ASISTENCIAS
                        Text("Asistencia a entrenamientos", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        if (child.attendanceSummary.total == 0) {
                            Body("Sin entrenamientos registrados.")
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Metric("${child.attendanceSummary.porcentaje}%", "asistencia", modifier = Modifier.weight(1f))
                                Metric("${child.attendanceSummary.presentes}/${child.attendanceSummary.total}", "presentes", modifier = Modifier.weight(1f))
                                Metric("${child.attendanceSummary.tardes + child.attendanceSummary.ausentes}", "faltas", modifier = Modifier.weight(1f))
                            }
                        }

                        SoftDivider()

                        // MENSUALIDADES
                        Text("Mensualidades (mensualidades)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        if (child.monthlyDues.isEmpty()) {
                            Body("No se registran mensualidades emitidas.")
                        } else {
                            child.monthlyDues.forEach { due ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Periodo ${due.periodo}", fontWeight = FontWeight.SemiBold)
                                        if (due.venceEnText.isNotBlank()) {
                                            Body("Vence: ${due.venceEnText}")
                                        }
                                    }
                                    Badge(due.estado, color = toneForState(due.estado))
                                }
                            }
                        }
                    }
                }
            }

            if (!loading) SecondaryAction("Actualizar estado familiar", icon = Icons.Default.Refresh, onClick = { revision++ })
            SecondaryAction("Cerrar sesión", icon = Icons.AutoMirrored.Filled.Logout, onClick = onLogout)
        }
    }
}

// =====================================================
// PANTALLA 39: INICIO DEL ADMINISTRADOR (AdminHomeScreen)
// =====================================================

@Composable
fun AdminHomeScreen(
    userName: String = "Administrador",
    onNavigate: (Int) -> Unit
) {
    var directory by remember { mutableStateOf(TeamDirectoryState()) }
    DisposableEffect(Unit) {
        val stop = TeamRepository.observeTeams { directory = it }
        onDispose { stop() }
    }
    ScreenFrame {
        MockCard(containerColor = ForestDeep) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Eyebrow("PANEL DE ADMINISTRACIÓN", Lime)
                    Text("Hola, $userName", color = Color.White,
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Body(directory.academyName.ifBlank { "Tu academia" }, Color.White.copy(alpha = .8f))
                }
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Lime, modifier = Modifier.size(40.dp))
            }
        }

        SectionTitle("Tu academia")
        when {
            directory.loading -> Body("Cargando tus equipos…")
            directory.error != null -> Notice(directory.error!!, warning = true)
            else -> MockCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("${directory.teams.size} equipos activos",
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Forest)
                        Body("Consulta los planteles o registra un equipo nuevo.")
                    }
                    Icon(Icons.Default.Groups, contentDescription = null, tint = Forest, modifier = Modifier.size(32.dp))
                }
                SecondaryAction("Gestionar equipos", onClick = { onNavigate(4) })
            }
        }
        SectionTitle("Gestión deportiva y de roles")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MockCard(Modifier.weight(1f).clickable { onNavigate(4) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = Forest, modifier = Modifier.size(18.dp))
                    Eyebrow("01 · EQUIPOS")
                }
                Text("Equipos y planteles", fontWeight = FontWeight.Bold, color = Forest)
                Body("Ver y crear")
            }
            MockCard(Modifier.weight(1f).clickable { onNavigate(36) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.SportsSoccer, contentDescription = null, tint = Forest, modifier = Modifier.size(18.dp))
                    Eyebrow("02 · PARTIDOS")
                }
                Text("Programación", fontWeight = FontWeight.Bold, color = Forest)
                Body("Crear y gestionar")
            }
        }
        MockCard(Modifier.clickable { onNavigate(28) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Forest, modifier = Modifier.size(18.dp))
                        Eyebrow("03 · ROLES Y APROBACIONES (US-028)")
                    }
                    Text("Aprobación de entrenadores", fontWeight = FontWeight.Bold, color = Forest, style = MaterialTheme.typography.titleMedium)
                    Body("Revisa solicitudes de nuevos entrenadores y aprueba su acceso.")
                }
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Forest, modifier = Modifier.size(20.dp))
            }
        }
        Notice("Desde la aprobación de entrenadores puedes habilitar cuentas para asignarles un equipo.")
    }
}

// =====================================================
// PANTALLA 28: APROBACIÓN DE ENTRENADORES (CoachApprovalScreen)
// =====================================================

@Composable
fun CoachApprovalScreen(
    academyId: String = "",
    onNavigate: (Int) -> Unit = {}
) {
    val repository = remember { CoachManagementRepository() }
    val scope = rememberCoroutineScope()
    var pendingList by remember { mutableStateOf<List<DirectoryCoach>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var actionState by remember { mutableStateOf<String?>(null) }
    val effectiveAcademy = academyId.ifBlank { FirebaseMatchManager.DEMO_ACADEMY_ID }

    DisposableEffect(effectiveAcademy) {
        loading = true
        errorMessage = null
        val stopListener = repository.observePendingCoaches(
            academyId = effectiveAcademy,
            onChanged = {
                pendingList = it
                loading = false
            },
            onError = {
                errorMessage = "No se pudieron consultar solicitudes: $it"
                loading = false
            }
        )
        onDispose { stopListener() }
    }

    ScreenFrame {
        Eyebrow("GESTIÓN DE ROLES (US-028)", Forest)
        Text(
            "Aprobación de Entrenadores",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Forest
        )
        Body("Revisa y aprueba las solicitudes de nuevos entrenadores para habilitar su acceso a tu academia.")

        actionState?.let { Notice(it) }
        errorMessage?.let { Notice(it, warning = true) }

        when {
            loading -> Body("Consultando solicitudes de entrenadores pendientes en tiempo real…")
            pendingList.isEmpty() && errorMessage == null -> MockCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Forest, modifier = Modifier.size(28.dp))
                    Column {
                        Text("No hay solicitudes pendientes", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Body("Todos los entrenadores registrados ya han sido aprobados o no hay solicitudes pendientes.")
                    }
                }
            }
            else -> pendingList.forEach { coach ->
                MockCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(coach.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Body("UID: ${coach.uid}")
                            Badge("Solicitud Pendiente", color = Amber, textColor = Color(0xFFB45309))
                        }
                        Button(onClick = {
                            actionState = "Aprobando a ${coach.name}…"
                            scope.launch {
                                try {
                                    repository.approveCoach(effectiveAcademy, coach.uid)
                                    actionState = "¡${coach.name} ha sido APROBADO! Puedes asignarle un equipo en 'Gestionar Equipos'."
                                } catch (e: Exception) {
                                    actionState = "Error al aprobar: ${e.localizedMessage}"
                                }
                            }
                        }) {
                            Text("Aprobar")
                        }
                    }
                }
            }
        }

        ParentChildLinkingCard()

        SectionTitle("Siguiente paso")
        MockCard(modifier = Modifier.clickable { onNavigate(4) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Asignar entrenador a un equipo", fontWeight = FontWeight.Bold, color = Forest)
                    Body("Ve a 'Gestionar Equipos' para asignar un entrenador principal a tus categorías.")
                }
                Icon(Icons.Default.Groups, contentDescription = null, tint = Forest, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentChildLinkingCard() {
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }
    val scope = rememberCoroutineScope()

    var parents by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var players by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var selectedParentUid by remember { mutableStateOf("") }
    var selectedParentName by remember { mutableStateOf("") }
    var selectedPlayerUid by remember { mutableStateOf("") }
    var selectedPlayerName by remember { mutableStateOf("") }

    var expandedParent by remember { mutableStateOf(false) }
    var expandedPlayer by remember { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var linksList by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var revision by remember { mutableIntStateOf(0) }

    LaunchedEffect(revision) {
        try {
            // 1. Load parents
            val parentDocs = firestore.collection("usuarios")
                .whereEqualTo("rol", "Padre de familia")
                .get().await().documents
            val pList = parentDocs.map { doc ->
                val name = listOfNotNull(doc.getString("nombre"), doc.getString("apellidos")).joinToString(" ").trim()
                    .ifBlank { doc.getString("email") ?: "Padre (${doc.id.take(8)})" }
                doc.id to name
            }.sortedBy { it.second.lowercase() }
            parents = pList

            // 2. Load players
            val playerDocs = firestore.collection("usuarios")
                .whereEqualTo("rol", "Jugador")
                .get().await().documents
            val jList = playerDocs.map { doc ->
                val name = listOfNotNull(doc.getString("nombre"), doc.getString("apellidos")).joinToString(" ").trim()
                    .ifBlank { doc.getString("email") ?: "Jugador (${doc.id.take(8)})" }
                doc.id to name
            }.sortedBy { it.second.lowercase() }
            players = jList

            // 3. Load active links
            val activeLinks = mutableListOf<Pair<String, String>>()
            for ((pUid, pName) in pList) {
                val childDocs = firestore.collection("vinculosApoderado")
                    .document(pUid)
                    .collection("jugadores")
                    .get().await().documents
                for (cDoc in childDocs) {
                    val cUid = cDoc.getString("jugadorUid") ?: cDoc.id
                    val cName = jList.firstOrNull { it.first == cUid }?.second ?: "Jugador ($cUid)"
                    activeLinks.add("$pName (Padre)" to "$cName (Hijo)")
                }
            }
            linksList = activeLinks
        } catch (_: Exception) {
            parents = listOf("padre-demo" to "Padre de Familia Demo")
            players = listOf("cedros-09" to "Thiago Ramos")
        }
    }

    MockCard {
        SectionTitle("Vínculos de Apoderado (US-025)")
        Body("Asocia a un Padre de familia con su hijo (Jugador) para habilitar el seguimiento deportivo y mensualidades.")

        message?.let { Notice(it) }

        Text("Selecciona el Padre de familia", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        ExposedDropdownMenuBox(
            expanded = expandedParent,
            onExpandedChange = { if (!busy) expandedParent = it }
        ) {
            OutlinedTextField(
                value = selectedParentName.ifBlank { "Selecciona un Padre" },
                onValueChange = {}, readOnly = true, label = { Text("Padre de familia") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expandedParent) },
                modifier = Modifier.menuAnchor().fillMaxWidth(), enabled = !busy
            )
            ExposedDropdownMenu(expanded = expandedParent, onDismissRequest = { expandedParent = false }) {
                parents.forEach { (uid, name) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            selectedParentUid = uid
                            selectedParentName = name
                            expandedParent = false
                        }
                    )
                }
            }
        }

        Text("Selecciona el Hijo / Jugador", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        ExposedDropdownMenuBox(
            expanded = expandedPlayer,
            onExpandedChange = { if (!busy) expandedPlayer = it }
        ) {
            OutlinedTextField(
                value = selectedPlayerName.ifBlank { "Selecciona un Jugador" },
                onValueChange = {}, readOnly = true, label = { Text("Hijo / Deportista") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expandedPlayer) },
                modifier = Modifier.menuAnchor().fillMaxWidth(), enabled = !busy
            )
            ExposedDropdownMenu(expanded = expandedPlayer, onDismissRequest = { expandedPlayer = false }) {
                players.forEach { (uid, name) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            selectedPlayerUid = uid
                            selectedPlayerName = name
                            expandedPlayer = false
                        }
                    )
                }
            }
        }

        Button(
            enabled = !busy && selectedParentUid.isNotBlank() && selectedPlayerUid.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                busy = true
                message = "Vincular apoderado e hijo..."
                scope.launch {
                    try {
                        val adminUid = auth.currentUser?.uid ?: "admin"
                        val linkMap = hashMapOf(
                            "jugadorUid" to selectedPlayerUid,
                            "estado" to "ACTIVO",
                            "creadoEn" to com.google.firebase.Timestamp.now(),
                            "creadoPor" to adminUid,
                            "privacidad" to mapOf("verPerfil" to true, "verMensualidades" to true, "verEstadisticas" to true)
                        )
                        firestore.collection("vinculosApoderado")
                            .document(selectedParentUid)
                            .collection("jugadores")
                            .document(selectedPlayerUid)
                            .set(linkMap, com.google.firebase.firestore.SetOptions.merge())
                            .await()

                        message = "¡Vínculo creado exitosamente entre $selectedParentName y $selectedPlayerName!"
                        selectedParentUid = ""
                        selectedParentName = ""
                        selectedPlayerUid = ""
                        selectedPlayerName = ""
                        revision++
                    } catch (e: Exception) {
                        message = "Error al vincular: ${e.localizedMessage}"
                    } finally {
                        busy = false
                    }
                }
            }
        ) {
            Text(if (busy) "Vinculando..." else "Crear vínculo de apoderado")
        }

        if (linksList.isNotEmpty()) {
            SoftDivider()
            Text("Vínculos activos registrados", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            linksList.forEach { (p, j) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(p, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        Body("Vinculado con: $j")
                    }
                    Badge("ACTIVO", color = Mint, textColor = Forest)
                }
            }
        }
    }
}
