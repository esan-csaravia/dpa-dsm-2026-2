package com.example.sportprog3.presentation.teams

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sportprog3.data.remote.AcademyTeam
import com.example.sportprog3.data.remote.DemoRecruitmentRepository
import com.example.sportprog3.data.remote.DemoRecruitmentState
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.MockCard
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.SectionTitle
import com.example.sportprog3.presentation.components.SoftDivider
import com.example.sportprog3.ui.theme.Forest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoRecruitmentCard(team: AcademyTeam, isAdmin: Boolean) {
    val repository = remember { DemoRecruitmentRepository() }
    val scope = rememberCoroutineScope()
    var data by remember(team) { mutableStateOf<DemoRecruitmentState?>(null) }
    var revision by remember(team) { mutableStateOf(0) }
    var busy by remember(team) { mutableStateOf(false) }
    var error by remember(team) { mutableStateOf<String?>(null) }
    var message by remember(team) { mutableStateOf<String?>(null) }
    var selected by remember(team) { mutableStateOf<String?>(null) }
    var expanded by remember(team) { mutableStateOf(false) }

    LaunchedEffect(team, revision) {
        try {
            data = repository.load(team)
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            data = null
            error = "No se pudieron cargar las incorporaciones: ${e.localizedMessage ?: "error de Firestore"}"
        }
    }

    fun runAction(action: suspend () -> Unit, success: String) {
        busy = true
        error = null
        message = null
        scope.launch {
            try {
                action()
                selected = null
                message = success
                revision++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.localizedMessage ?: "No se pudo completar la operación."
            } finally {
                busy = false
            }
        }
    }

    MockCard {
        SectionTitle("Incorporar Jugadores al Plantel (US-040)")
        Body(if (isAdmin) "Un deportista solo puede pertenecer a UN equipo activo a la vez. Si pertenece a otro equipo, debes desvincularlo antes."
             else "Selecciona un jugador libre para solicitar su incorporación al equipo.")
        val current = data
        if (current == null && error == null) Body("Cargando deportistas registrados…")

        if (current != null) {
            val candidates = current.candidates
            val selectedCandidate = candidates.firstOrNull { it.uid == selected }
            val isAssignedToOther = selectedCandidate?.assignedTeam != null

            if (candidates.isEmpty()) {
                Body("No hay deportistas disponibles para incorporar en este equipo.")
            } else {
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (!busy) expanded = it }) {
                    OutlinedTextField(
                        value = selectedCandidate?.let {
                            if (it.assignedTeam != null) "${it.name} (Asignado a: ${it.assignedTeam})" else it.name
                        }.orEmpty(),
                        onValueChange = {}, readOnly = true, label = { Text("Selecciona el deportista / jugador") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(), enabled = !busy,
                        shape = RoundedCornerShape(14.dp)
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        candidates.forEach { candidate ->
                            val label = if (candidate.assignedTeam != null)
                                "${candidate.name}  —  [Asignado a: ${candidate.assignedTeam}]"
                            else candidate.name

                            DropdownMenuItem(
                                text = { Text(label, fontWeight = if (candidate.assignedTeam == null) FontWeight.Bold else FontWeight.Normal) },
                                onClick = {
                                    selected = candidate.uid
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                if (isAssignedToOther) {
                    Notice("⚠ Este jugador pertenece actualmente al equipo '${selectedCandidate?.assignedTeam}'. Para asignarlo a este equipo, primero debes desvincularlo de su equipo actual en el menú del plantel.", warning = true)
                }

                Button(
                    enabled = !busy && selected != null && !isAssignedToOther,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Forest),
                    onClick = {
                        selectedCandidate?.let { candidate ->
                            if (isAdmin) {
                                runAction({ repository.incorporateDirectly(team, candidate) }, "¡${candidate.name} ha sido incorporado al plantel activo!")
                            } else {
                                runAction({ repository.request(team, candidate) }, "Solicitud enviada al administrador.")
                            }
                        }
                    }
                ) {
                    Text(if (busy) "Procesando…" else if (isAdmin) "＋ Incorporar al Plantel Directamente" else "Solicitar incorporación")
                }
            }
        }

        if (current != null && current.requests.isNotEmpty()) {
            SoftDivider()
            Text("Solicitudes pendientes de aprobación", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            val requests = if (isAdmin) current.requests.filter { it.state == "SOLICITADA" } else current.requests
            if (requests.isEmpty()) Body(if (isAdmin) "No hay solicitudes pendientes de revisión." else "Aún no hay solicitudes.")
            requests.forEach { request ->
                Text(request.name, fontWeight = FontWeight.Bold)
                Body(when (request.state) {
                    "SOLICITADA" -> "Pendiente de aprobación del administrador"
                    "APROBADA" -> "Aprobada"
                    "RECHAZADA" -> "Rechazada"
                    else -> "Estado desconocido"
                })
                if (isAdmin) {
                    Button(enabled = !busy, onClick = {
                        runAction({ repository.resolve(team, request, true) }, "Jugador incorporado al plantel.")
                    }) { Text("Aprobar incorporación") }
                    TextButton(enabled = !busy, onClick = {
                        runAction({ repository.resolve(team, request, false) }, "Solicitud rechazada.")
                    }) { Text("Rechazar") }
                }
            }
        }

        error?.let {
            Notice(it, warning = true)
            TextButton(enabled = !busy, onClick = { revision++ }) { Text("Actualizar") }
        }
        message?.let { Notice(it) }
        if (current != null) TextButton(enabled = !busy, onClick = { revision++ }) { Text("Actualizar lista de deportistas") }
    }
}
