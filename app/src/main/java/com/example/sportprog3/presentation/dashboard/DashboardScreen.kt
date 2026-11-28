package com.example.sportprog3.presentation.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sportprog3.data.remote.MatchContext
import com.example.sportprog3.data.remote.MatchSchedulingRepository
import com.example.sportprog3.data.remote.MatchSelection
import com.example.sportprog3.data.remote.ScheduledMatch
import com.example.sportprog3.data.remote.SchedulingTeam
import com.example.sportprog3.data.remote.TeamDirectoryState
import com.example.sportprog3.data.remote.TeamRepository
import com.example.sportprog3.presentation.components.Badge
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.Eyebrow
import com.example.sportprog3.presentation.components.MockCard
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.ScreenFrame
import com.example.sportprog3.presentation.components.SectionTitle
import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.ForestDeep
import com.example.sportprog3.ui.theme.Lime
import com.example.sportprog3.ui.theme.Mint
import com.example.sportprog3.ui.theme.Rose
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException

@Composable
fun DashboardScreen(userName: String, onNavigate: (Int) -> Unit) {
    var directory by remember { mutableStateOf(TeamDirectoryState()) }
    var upcoming by remember { mutableStateOf<Pair<SchedulingTeam, ScheduledMatch>?>(null) }
    var loadingMatches by remember { mutableStateOf(true) }
    var matchError by remember { mutableStateOf<String?>(null) }
    val scheduling = remember { MatchSchedulingRepository() }

    DisposableEffect(Unit) {
        val stop = TeamRepository.observeTeams { directory = it }
        onDispose { stop() }
    }

    LaunchedEffect(directory.academyId, directory.teams.map { it.id }) {
        loadingMatches = true
        matchError = null
        upcoming = null
        try {
            val access = scheduling.loadAccess()
            val teams = scheduling.loadTeams(access)
            val now = System.currentTimeMillis()
            val allMatches = teams.flatMap { team ->
                scheduling.loadMatches(access, team.id)
                    .map { team to it }
            }
            val liveMatch = allMatches.firstOrNull { it.second.isInProgress() }
            val nextUpcoming = allMatches
                .filter { it.second.isPendingStart() && it.second.fechaMillis >= now }
                .minByOrNull { it.second.fechaMillis }
            upcoming = liveMatch ?: nextUpcoming
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            matchError = e.localizedMessage ?: "No se pudieron cargar los próximos partidos."
        } finally {
            loadingMatches = false
        }
    }

    ScreenFrame {
        MockCard(containerColor = ForestDeep) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Eyebrow("TU ESPACIO DE ENTRENADOR", Lime)
                    Text(
                        "¡Hola, $userName!",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Body(directory.academyName.ifBlank { "SportPro" }, Color.White.copy(alpha = .8f))
                }
                Icon(
                    Icons.Default.SportsSoccer,
                    contentDescription = null,
                    tint = Lime,
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        SectionTitle(if (upcoming?.second?.isInProgress() == true) "Partido en curso" else "Próximo partido")
        when {
            loadingMatches -> Body("Cargando partidos…")
            matchError != null -> Notice(matchError!!, warning = true)
            upcoming == null -> Body("No tienes partidos programados próximamente.")
            else -> {
                val (team, match) = upcoming!!
                val isLive = match.isInProgress()
                MockCard(modifier = Modifier.clickable {
                    MatchSelection.select(MatchContext(directory.academyId, team.id, match.id))
                    onNavigate(12)
                }) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Eyebrow(if (isLive) "PARTIDO EN VIVO" else "SIGUIENTE EN LA AGENDA")
                        Badge(
                            if (isLive) "EN VIVO" else "PROGRAMADO",
                            color = if (isLive) Rose else Mint,
                            textColor = if (isLive) Color(0xFF991B1B) else Forest,
                            icon = if (isLive) Icons.Default.SportsSoccer else Icons.Default.Schedule
                        )
                    }
                    Text("${team.nombre} vs ${match.rivalNombre}", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                    val date = Instant.ofEpochMilli(match.fechaMillis).atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = Forest, modifier = Modifier.size(16.dp))
                        Body(date)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.Place, contentDescription = null, tint = Forest, modifier = Modifier.size(16.dp))
                        Body(match.ubicacion)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (isLive) "Continuar partido en vivo" else "Preparar alineación y partido",
                            color = Forest,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Forest, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        SectionTitle("Mis equipos")
        when {
            directory.loading -> Body("Cargando equipos…")
            directory.error != null -> Notice(directory.error!!, warning = true)
            directory.teams.isEmpty() -> Body("No tienes equipos activos asignados.")
            else -> directory.teams.forEach { team ->
                MockCard(modifier = Modifier.clickable { onNavigate(4) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(team.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Body(listOf(team.season, team.playerCount?.let { "$it jugadores" } ?: "Consultando plantel…")
                                .filter(String::isNotBlank).joinToString(" · "))
                        }
                        Icon(Icons.Default.Groups, contentDescription = null, tint = Forest, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }

        SectionTitle("Accesos rápidos")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction("Equipos", Icons.Default.Groups, Modifier.weight(1f)) { onNavigate(4) }
            QuickAction("Entrenamientos", Icons.Default.FitnessCenter, Modifier.weight(1f)) { onNavigate(8) }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction("Partidos", Icons.Default.SportsSoccer, Modifier.weight(1f)) { onNavigate(12) }
            QuickAction("Alineación", Icons.Default.FormatListNumbered, Modifier.weight(1f)) { onNavigate(11) }
        }
    }
}

@Composable
private fun QuickAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    MockCard(modifier = modifier.clickable { onClick() }) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Forest, modifier = Modifier.size(22.dp))
            Column {
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Forest)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Abrir", color = Forest, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Forest, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}
