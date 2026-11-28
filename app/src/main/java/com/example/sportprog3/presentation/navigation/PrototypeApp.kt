package com.example.sportprog3.presentation.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.example.sportprog3.presentation.auth.AuthRepository
import com.example.sportprog3.presentation.auth.AuthScreens
import com.example.sportprog3.presentation.auth.SessionMode
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.AccountIdentifier
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.PrimaryAction
import com.example.sportprog3.presentation.components.ScreenFrame
import com.example.sportprog3.presentation.community.CommunityScreens
import com.example.sportprog3.presentation.dashboard.AdminHomeScreen
import com.example.sportprog3.presentation.dashboard.CoachApprovalScreen
import com.example.sportprog3.presentation.dashboard.DashboardScreen
import com.example.sportprog3.presentation.dashboard.ParentHomeScreen
import com.example.sportprog3.presentation.dashboard.PlayerHomeScreen
import com.example.sportprog3.presentation.inbox.InboxScreen
import com.example.sportprog3.presentation.match.MatchScheduleScreen
import com.example.sportprog3.presentation.match.MatchScreens
import com.example.sportprog3.data.remote.AcademyTeam
import com.example.sportprog3.data.remote.MatchSelection
import com.example.sportprog3.presentation.teams.TeamScreens
import com.example.sportprog3.presentation.training.TrainingScreens
import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.ForestDeep
import com.example.sportprog3.ui.theme.Lime
import com.example.sportprog3.ui.theme.Mint
import com.example.sportprog3.ui.theme.Muted
import com.example.sportprog3.ui.theme.Paper
import com.example.sportprog3.ui.theme.Pitch
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp

private fun iconForRoute(routeId: Int): ImageVector = when (routeId) {
    3, 37, 38, 39 -> Icons.Default.Home
    4, 5, 6 -> Icons.Default.Groups
    8, 9 -> Icons.Default.FitnessCenter
    10, 11, 12, 13, 14, 15, 16, 21, 36 -> Icons.Default.SportsSoccer
    17, 18, 20 -> Icons.Default.Forum
    19, 7 -> Icons.Default.AdminPanelSettings
    else -> Icons.Default.MoreHoriz
}

@Composable
fun PrototypeApp() {
    var selectedId by remember { mutableIntStateOf(1) }
    var userRole by remember { mutableStateOf<AppRole?>(null) }
    var userName by remember { mutableStateOf("") }
    var sessionMode by remember { mutableStateOf(SessionMode.ENABLED) }
    var liveMatchChosen by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<NavigationEntry>>(emptyList()) }
    var selectedTeam by remember { mutableStateOf<AcademyTeam?>(null) }
    var matchPreferredTeam by remember { mutableStateOf<AcademyTeam?>(null) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val available = RoleRoutes.available(userRole)
    val route = RoleRoutes.routes.first { it.id == selectedId }
    val isAuth = selectedId in 1..2

    fun currentEntry() = NavigationEntry(
        selectedId, liveMatchChosen, MatchSelection.current.value.takeIf { liveMatchChosen },
        selectedTeam.takeIf { selectedId == 5 },
        matchPreferredTeam.takeIf { selectedId in listOf(11, 36) }
    )

    fun navigateTo(screen: Int) {
        if (!RoleRoutes.canNavigate(userRole, screen)) {
            scope.launch { snackbar.showSnackbar("Esta vista no está disponible para tu rol.") }
            return
        }
        if (screen in setOf(13, 14) && !liveMatchChosen) {
            navigateTo(12)
            scope.launch { snackbar.showSnackbar("Selecciona primero un partido autorizado.") }
            return
        }
        val next = NavigationEntry(screen, if (screen == 12) false else liveMatchChosen,
            MatchSelection.current.value.takeIf { screen != 12 && liveMatchChosen },
            selectedTeam.takeIf { screen == 5 },
            selectedTeam.takeIf { screen == 36 && selectedId == 5 })
        history = NavigationHistory.push(history, currentEntry(), next)
        if (screen == 36 || screen == 11) {
            matchPreferredTeam = if (screen == 36 && selectedId == 5) selectedTeam else null
        }
        if (screen == 12) liveMatchChosen = false
        selectedId = screen
    }

    fun back() {
        NavigationHistory.back(history)?.let { (remaining, previous) ->
            history = remaining
            selectedId = previous.route
            liveMatchChosen = previous.liveMatchChosen
            previous.match?.let(MatchSelection::select)
            if (previous.route == 5) selectedTeam = previous.team
            if (previous.route in listOf(11, 36)) matchPreferredTeam = previous.preferredMatchTeam
        }
    }

    fun openLiveMatch() {
        val next = NavigationEntry(12, true, MatchSelection.current.value)
        history = NavigationHistory.push(history, currentEntry(), next)
        liveMatchChosen = true
        selectedId = 12
    }

    fun logout() {
        AuthRepository.logout()
        userRole = null
        userName = ""
        sessionMode = SessionMode.ENABLED
        liveMatchChosen = false
        selectedTeam = null
        matchPreferredTeam = null
        history = emptyList()
        selectedId = 1
        scope.launch { drawerState.close() }
    }

    DisposableEffect(userRole) {
        val uid = if (userRole != null) FirebaseAuth.getInstance().currentUser?.uid else null
        val listener = uid?.let {
            FirebaseFirestore.getInstance().collection("accesos").document(it)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        sessionMode = SessionMode.PENDING
                        scope.launch { snackbar.showSnackbar("No se pudo comprobar el estado de tu cuenta.") }
                    } else if (snapshot != null && !snapshot.metadata.isFromCache) {
                        when (snapshot.get("estadoCuenta") as? String) {
                            "BLOQUEADA" -> {
                                logout()
                                scope.launch { snackbar.showSnackbar("Tu cuenta está bloqueada.") }
                            }
                            "RESTRINGIDA" -> sessionMode =
                                if (userRole == AppRole.PLAYER) SessionMode.RESTRICTED else SessionMode.PENDING
                            "ACTIVA" -> Unit
                            else -> sessionMode = SessionMode.PENDING
                        }
                    }
                }
        }
        onDispose { listener?.remove() }
    }

    if (userRole != null && sessionMode != SessionMode.ENABLED) {
        ScreenFrame {
            Text("SPORTPRO G3", color = Forest, fontWeight = FontWeight.Black)
            Text("Hola, $userName", style = MaterialTheme.typography.headlineSmall)
            if (sessionMode == SessionMode.RESTRICTED) {
                Notice("Tu cuenta está restringida. Necesitas un vínculo activo con tu padre o apoderado.", warning = true)
                Body("La aprobación del vínculo desde la aplicación aún no está disponible. Contacta a tu academia.")
            } else {
                Notice("Tu cuenta o tu acceso a la academia está pendiente de habilitación.", warning = true)
                Body("El flujo de solicitud y aprobación aún no está disponible en la aplicación. Contacta al administrador de tu academia y vuelve a iniciar sesión cuando se habilite tu acceso.")
                if (userRole == AppRole.COACH) {
                    FirebaseAuth.getInstance().currentUser?.uid?.let { AccountIdentifier(it) }
                }
            }
            PrimaryAction("Cerrar sesión", onClick = ::logout)
        }
        return
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && history.isNotEmpty()) { back() }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isAuth,
        drawerContent = {
            if (!isAuth) {
                ModalDrawerSheet(drawerContainerColor = Paper) {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        item {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text("SPORTPRO", color = Forest, fontWeight = FontWeight.Black,
                                    style = MaterialTheme.typography.headlineSmall)
                                Text(userName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(userRole?.label.orEmpty(), color = Forest)
                                Text("Las vistas indicadas como prototipo usan datos demostrativos.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        available.groupBy { it.group }.forEach { (group, routes) ->
                            item {
                                Text(
                                    group.uppercase(),
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                    color = Pitch,
                                    fontWeight = FontWeight.Black,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            items(routes, key = { it.id }) { item ->
                                NavigationDrawerItem(
                                    icon = {
                                        Icon(
                                            iconForRoute(item.id),
                                            contentDescription = null,
                                            tint = if (selectedId == item.id) Forest else Pitch
                                        )
                                    },
                                    label = {
                                        Column {
                                            Text(RoleRoutes.title(item, userRole), fontWeight = FontWeight.Bold)
                                            if (item.prototype) Text("Prototipo", style = MaterialTheme.typography.labelSmall, color = Muted)
                                        }
                                    },
                                    selected = selectedId == item.id,
                                    onClick = {
                                        navigateTo(item.id)
                                        scope.launch { drawerState.close() }
                                    },
                                    colors = NavigationDrawerItemDefaults.colors(
                                        selectedContainerColor = Mint,
                                        selectedIconColor = Forest,
                                        selectedTextColor = Forest,
                                        unselectedContainerColor = Color.Transparent
                                    ),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    TextButton(onClick = ::logout, modifier = Modifier.padding(12.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = Forest, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Cerrar sesión", color = Forest, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Paper,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (!isAuth) {
                    NavigationBar(containerColor = Color.White, tonalElevation = 2.dp) {
                        userRole?.homeId?.let { target ->
                            NavigationBarItem(
                                selected = selectedId == target,
                                onClick = { navigateTo(target) },
                                icon = { Icon(Icons.Default.Home, contentDescription = null) },
                                label = { Text("Inicio", fontWeight = FontWeight.Bold) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = Mint, selectedIconColor = Forest)
                            )
                        }
                        if (RoleRoutes.canNavigate(userRole, 4)) {
                            NavigationBarItem(
                                selected = selectedId in 4..5,
                                onClick = { navigateTo(4) },
                                icon = { Icon(Icons.Default.Groups, contentDescription = null) },
                                label = { Text("Equipos", fontWeight = FontWeight.Bold) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = Mint, selectedIconColor = Forest)
                            )
                        }
                        if (RoleRoutes.canNavigate(userRole, 8)) {
                            NavigationBarItem(
                                selected = selectedId in 8..9,
                                onClick = { navigateTo(8) },
                                icon = { Icon(Icons.Default.FitnessCenter, contentDescription = null) },
                                label = { Text("Entrenar", fontWeight = FontWeight.Bold) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = Mint, selectedIconColor = Forest)
                            )
                        }
                        val matchTarget = if (RoleRoutes.canNavigate(userRole, 12)) 12 else 36
                        if (RoleRoutes.canNavigate(userRole, matchTarget)) {
                            NavigationBarItem(
                                selected = selectedId in listOf(10, 11, 12, 13, 14, 36),
                                onClick = { navigateTo(matchTarget) },
                                icon = { Icon(Icons.Default.SportsSoccer, contentDescription = null) },
                                label = { Text("Partidos", fontWeight = FontWeight.Bold) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = Mint, selectedIconColor = Forest)
                            )
                        }
                        NavigationBarItem(
                            selected = drawerState.isOpen,
                            onClick = { scope.launch { drawerState.open() } },
                            icon = { Icon(Icons.Default.Menu, contentDescription = null) },
                            label = { Text("Más", fontWeight = FontWeight.Bold) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = Mint, selectedIconColor = Forest)
                        )
                    }
                }
            },
            topBar = {
                if (!isAuth) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ForestDeep)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (history.isNotEmpty()) back() else scope.launch { drawerState.open() }
                            }
                        ) {
                            Icon(
                                if (history.isNotEmpty()) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Menu,
                                contentDescription = if (history.isNotEmpty()) "Volver" else "Abrir menú",
                                tint = Color.White
                            )
                        }
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.SportsSoccer, contentDescription = null, tint = Lime, modifier = Modifier.size(22.dp))
                            Column {
                                Text("SPORTPRO G3", color = Lime, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                                Text(RoleRoutes.title(route, userRole), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                when (selectedId) {
                    1, 2 -> AuthScreens(
                        screen = selectedId,
                        onNavigate = ::navigateTo,
                        onLoginSuccess = { role, name, mode ->
                            val resolvedRole = AppRole.fromProfile(role)
                            if (resolvedRole == null) {
                                logout()
                                scope.launch { snackbar.showSnackbar("El perfil tiene un rol no reconocido.") }
                            } else {
                                userRole = resolvedRole
                                userName = name
                                sessionMode = mode
                                liveMatchChosen = false
                                selectedTeam = null
                                matchPreferredTeam = null
                                history = emptyList()
                                selectedId = resolvedRole.homeId
                            }
                        }
                    )
                    3 -> DashboardScreen(userName = userName, onNavigate = ::navigateTo)
                    37 -> PlayerHomeScreen(userName = userName, onLogout = ::logout)
                    38 -> ParentHomeScreen(userName = userName, onLogout = ::logout)
                    39 -> AdminHomeScreen(userName = userName, onNavigate = ::navigateTo)
                    28 -> CoachApprovalScreen(onNavigate = ::navigateTo)
                    4, 5, 6, 7 -> TeamScreens(
                        screen = selectedId,
                        selectedTeam = selectedTeam,
                        canManageCoaches = userRole == AppRole.ADMIN,
                        onTeamSelected = { selectedTeam = it },
                        onNavigate = ::navigateTo
                    )
                    8, 9 -> TrainingScreens(screen = selectedId, onNavigate = ::navigateTo)
                    10, 12, 13, 14, 15, 16, 21 -> MatchScreens(
                        screen = selectedId,
                        onNavigate = ::navigateTo,
                        showUpcomingMatches = selectedId == 12 && !liveMatchChosen,
                        onMatchSelected = ::openLiveMatch
                    )
                    17, 18, 19 -> CommunityScreens(selectedId)
                    20 -> InboxScreen()
                    11, 36 -> MatchScheduleScreen(preferredTeam = matchPreferredTeam, onOpenMatch = {
                        if (RoleRoutes.canNavigate(userRole, 12)) {
                            openLiveMatch()
                        } else {
                            scope.launch { snackbar.showSnackbar("Solo el entrenador puede abrir el operador.") }
                        }
                    })
                }
            }
        }
    }
}
