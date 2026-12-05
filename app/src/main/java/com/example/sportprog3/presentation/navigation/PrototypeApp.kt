package com.example.sportprog3.presentation.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.SportsSoccer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.sportprog3.data.remote.AcademyTeam
import com.example.sportprog3.data.remote.MatchSelection
import com.example.sportprog3.data.remote.TrainingSession
import com.example.sportprog3.presentation.auth.AuthRepository
import com.example.sportprog3.presentation.auth.AuthScreens
import com.example.sportprog3.presentation.auth.SessionMode
import com.example.sportprog3.presentation.community.CommunityScreens
import com.example.sportprog3.presentation.components.AccountIdentifier
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.PrimaryAction
import com.example.sportprog3.presentation.components.ScreenFrame
import com.example.sportprog3.presentation.dashboard.AdminHomeScreen
import com.example.sportprog3.presentation.dashboard.CoachApprovalScreen
import com.example.sportprog3.presentation.dashboard.DashboardScreen
import com.example.sportprog3.presentation.dashboard.ParentHomeScreen
import com.example.sportprog3.presentation.dashboard.PlayerHomeScreen
import com.example.sportprog3.presentation.inbox.InboxScreen
import com.example.sportprog3.presentation.match.MatchScheduleScreen
import com.example.sportprog3.presentation.match.MatchScreens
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

private fun iconForRoute(routeId: Int): ImageVector = when (routeId) {
    3, 37, 38, 39 -> Icons.Default.Home
    4, 5, 6 -> Icons.Default.Groups
    8, 9 -> Icons.Default.FitnessCenter
    10, 11, 12, 13, 14, 15, 16, 21, 36 -> Icons.Default.SportsSoccer
    17, 18, 20 -> Icons.Default.Forum
    19, 7 -> Icons.Default.AdminPanelSettings
    else -> Icons.Default.MoreHoriz
}

/** One-shot holder: the roster team chosen in the team list, consumed by the next navigation to the roster. */
private class PendingTeam {
    private var team: AcademyTeam? = null
    fun set(value: AcademyTeam) { team = value }
    fun take(): AcademyTeam? = team.also { team = null }
}

private fun NavBackStackEntry?.teamArg(): AcademyTeam? =
    this?.arguments?.let { args -> AppRoutes.parseTeam { args.getString(it) } }

private fun NavBackStackEntry?.matchArg() =
    this?.arguments?.let { args -> AppRoutes.parseMatch { args.getString(it) } }

/** Clears the whole back stack and returns to the login screen. */
private fun NavHostController.resetToLogin() {
    navigate(AppRoutes.route(1)) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

@Composable
fun PrototypeApp() {
    val navController = rememberNavController()
    var userRole by remember { mutableStateOf<AppRole?>(null) }
    var userName by remember { mutableStateOf("") }
    var sessionMode by remember { mutableStateOf(SessionMode.ENABLED) }
    var trainingSession by remember { mutableStateOf<TrainingSession?>(null) }
    val pendingTeam = remember { PendingTeam() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val available = RoleRoutes.available(userRole)

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentId = AppRoutes.idOf(currentRoute)
    val showChrome = NavigationPolicy.showsChrome(currentRoute)
    val canGoBack = backStackEntry != null && AppRoutes.idOf(
        navController.previousBackStackEntry?.destination?.route
    ).let { it != null && it !in 1..2 }

    fun message(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    // Everything below reads state at call time (State delegates / the controller), never values
    // captured at composition time, so callbacks held by the NavHost graph cannot go stale.

    /** Forgets every piece of per-session context. */
    fun clearSession() {
        userRole = null
        userName = ""
        sessionMode = SessionMode.ENABLED
        trainingSession = null
        pendingTeam.take()
        MatchSelection.reset()
    }

    fun logout() {
        AuthRepository.logout()
        navController.resetToLogin()
        clearSession()
        scope.launch { drawerState.close() }
    }

    fun navigateToBlocked() {
        navController.navigate(AppRoutes.BLOCKED) {
            popUpTo(AppRoutes.MAIN_GRAPH) { inclusive = true }
            launchSingleTop = true
        }
    }

    /** Navigates to [route] for [screen], returning to an existing entry instead of duplicating it. */
    fun goTo(screen: Int, route: String) {
        if (AppRoutes.reusesExistingEntry(screen) && navController.popBackStack(route, inclusive = false)) return
        navController.navigate(route) { launchSingleTop = true }
    }

    /** Single entry point applying the role/session guards to every navigation request. */
    fun guardedNavigate(screen: Int, liveMatchChosen: Boolean, onAllowed: () -> Unit) {
        when (val decision = NavigationPolicy.decide(userRole, sessionMode, screen, liveMatchChosen)) {
            NavDecision.Allow -> onAllowed()
            is NavDecision.Redirect -> {
                if (decision.route == AppRoutes.BLOCKED) navigateToBlocked()
                else navController.navigate(decision.route) { launchSingleTop = true }
                decision.message?.let(::message)
            }
            is NavDecision.Deny -> message(decision.message)
        }
    }

    fun navigateTo(screen: Int) {
        val entry = navController.currentBackStackEntry
        val currentId = AppRoutes.idOf(entry?.destination?.route)
        val liveMatch = entry.matchArg().takeIf { currentId in 12..14 }
        guardedNavigate(screen, liveMatch != null) {
            val route = when (screen) {
                5 -> AppRoutes.withTeam(5, pendingTeam.take() ?: entry.teamArg())
                36 -> AppRoutes.withTeam(36, entry.teamArg().takeIf { currentId == 5 })
                13, 14 -> AppRoutes.withMatch(screen, liveMatch)
                else -> AppRoutes.route(screen)
            }
            goTo(screen, route)
        }
    }

    fun openLiveMatch() {
        guardedNavigate(12, liveMatchChosen = true) {
            navController.navigate(AppRoutes.withMatch(12, MatchSelection.current.value))
        }
    }

    // After Activity recreation the NavController restores its back stack but the in-memory session
    // is gone: never show a restored authenticated destination without a session.
    LaunchedEffect(userRole, currentRoute) {
        if (NavigationPolicy.mustReturnToLogin(userRole, currentRoute)) {
            clearSession()
            navController.resetToLogin()
        }
    }

    DisposableEffect(userRole) {
        val uid = if (userRole != null) FirebaseAuth.getInstance().currentUser?.uid else null
        val listener = uid?.let {
            FirebaseFirestore.getInstance().collection("accesos").document(it)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        sessionMode = SessionMode.PENDING
                        message("No se pudo comprobar el estado de tu cuenta.")
                    } else if (snapshot != null && !snapshot.metadata.isFromCache) {
                        when (snapshot.get("estadoCuenta") as? String) {
                            "BLOQUEADA" -> {
                                logout()
                                message("Tu cuenta está bloqueada.")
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

    // A session downgraded while the user is inside the app moves to the blocked destination.
    LaunchedEffect(userRole, sessionMode, currentId) {
        if (userRole != null && sessionMode != SessionMode.ENABLED && currentId != null && currentId !in 1..2) {
            navigateToBlocked()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = showChrome,
        drawerContent = {
            if (showChrome) {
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
                                            tint = if (currentId == item.id) Forest else Pitch
                                        )
                                    },
                                    label = {
                                        Column {
                                            Text(RoleRoutes.title(item, userRole), fontWeight = FontWeight.Bold)
                                            if (item.prototype) Text("Prototipo", style = MaterialTheme.typography.labelSmall, color = Muted)
                                        }
                                    },
                                    selected = currentId == item.id,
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
                if (showChrome) {
                    NavigationBar(containerColor = Color.White, tonalElevation = 2.dp) {
                        userRole?.homeId?.let { target ->
                            NavigationBarItem(
                                selected = currentId == target,
                                onClick = { navigateTo(target) },
                                icon = { Icon(Icons.Default.Home, contentDescription = null) },
                                label = { Text("Inicio", fontWeight = FontWeight.Bold) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = Mint, selectedIconColor = Forest)
                            )
                        }
                        if (RoleRoutes.canNavigate(userRole, 4)) {
                            NavigationBarItem(
                                selected = currentId in 4..5,
                                onClick = { navigateTo(4) },
                                icon = { Icon(Icons.Default.Groups, contentDescription = null) },
                                label = { Text("Equipos", fontWeight = FontWeight.Bold) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = Mint, selectedIconColor = Forest)
                            )
                        }
                        if (RoleRoutes.canNavigate(userRole, 8)) {
                            NavigationBarItem(
                                selected = currentId in 8..9,
                                onClick = { navigateTo(8) },
                                icon = { Icon(Icons.Default.FitnessCenter, contentDescription = null) },
                                label = { Text("Entrenar", fontWeight = FontWeight.Bold) },
                                colors = NavigationBarItemDefaults.colors(indicatorColor = Mint, selectedIconColor = Forest)
                            )
                        }
                        val matchTarget = if (RoleRoutes.canNavigate(userRole, 12)) 12 else 36
                        if (RoleRoutes.canNavigate(userRole, matchTarget)) {
                            NavigationBarItem(
                                selected = currentId in listOf(10, 11, 12, 13, 14, 36),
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
                if (showChrome) {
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
                                if (canGoBack) navController.popBackStack() else scope.launch { drawerState.open() }
                            }
                        ) {
                            Icon(
                                if (canGoBack) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Menu,
                                contentDescription = if (canGoBack) "Volver" else "Abrir menú",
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
                                val route = RoleRoutes.routes.firstOrNull { it.id == currentId }
                                Text(
                                    route?.let { RoleRoutes.title(it, userRole) }.orEmpty(),
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                NavHost(navController = navController, startDestination = AppRoutes.AUTH_GRAPH) {
                    navigation(startDestination = AppRoutes.route(1), route = AppRoutes.AUTH_GRAPH) {
                        listOf(1, 2).forEach { id ->
                            composable(AppRoutes.pattern(id)) {
                                AuthScreens(
                                    screen = id,
                                    onNavigate = ::navigateTo,
                                    onLoginSuccess = { role, name, mode ->
                                        val resolvedRole = AppRole.fromProfile(role)
                                        if (resolvedRole == null) {
                                            logout()
                                            message("El perfil tiene un rol no reconocido.")
                                        } else {
                                            userRole = resolvedRole
                                            userName = name
                                            sessionMode = mode
                                            trainingSession = null
                                            pendingTeam.take()
                                            navController.navigate(AppRoutes.startDestination(resolvedRole, mode)) {
                                                popUpTo(AppRoutes.AUTH_GRAPH) { inclusive = true }
                                                launchSingleTop = true
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                    navigation(startDestination = AppRoutes.route(3), route = AppRoutes.MAIN_GRAPH) {
                        AppRoutes.allIds().filter { it !in 1..2 }.forEach { id ->
                            composable(
                                route = AppRoutes.pattern(id),
                                arguments = AppRoutes.argsFor(id).map {
                                    navArgument(it) {
                                        type = NavType.StringType
                                        nullable = true
                                        defaultValue = null
                                    }
                                }
                            ) { entry ->
                                val match = entry.matchArg()
                                val decision = NavigationPolicy.decide(
                                    userRole, sessionMode, id, id !in 13..14 || match != null
                                )
                                when {
                                    userRole == null -> Unit // logout in progress; auth graph is being shown
                                    decision is NavDecision.Allow -> {
                                        if (id in 12..14 && match != null) {
                                            LaunchedEffect(match) { MatchSelection.select(match) }
                                        }
                                        ScreenFor(
                                            id = id,
                                            entry = entry,
                                            role = userRole,
                                            userName = userName,
                                            trainingSession = trainingSession,
                                            onTrainingSession = { trainingSession = it },
                                            onTeamSelected = pendingTeam::set,
                                            onNavigate = ::navigateTo,
                                            onOpenLiveMatch = ::openLiveMatch,
                                            onLogout = ::logout,
                                            onMessage = ::message
                                        )
                                    }
                                    else -> LaunchedEffect(id, userRole, sessionMode) {
                                        // Defensive guard against any route reached outside navigateTo.
                                        if (decision is NavDecision.Redirect && decision.route == AppRoutes.BLOCKED) {
                                            navigateToBlocked()
                                        } else if (decision is NavDecision.Redirect) {
                                            navController.navigate(decision.route) {
                                                popUpTo(AppRoutes.MAIN_GRAPH) { inclusive = true }
                                            }
                                            decision.message?.let(::message)
                                        } else {
                                            (decision as? NavDecision.Deny)?.let { message(it.message) }
                                            userRole?.let {
                                                navController.navigate(AppRoutes.homeRoute(it)) {
                                                    popUpTo(AppRoutes.MAIN_GRAPH) { inclusive = true }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    composable(AppRoutes.BLOCKED) {
                        BlockedSessionScreen(userName, userRole, sessionMode, onLogout = ::logout)
                    }
                }
                // Declared after the NavHost so it takes priority over the NavController's back handling.
                BackHandler(enabled = drawerState.isOpen) {
                    scope.launch { drawerState.close() }
                }
            }
        }
    }
}

@Composable
private fun BlockedSessionScreen(
    userName: String,
    role: AppRole?,
    mode: SessionMode,
    onLogout: () -> Unit
) {
    ScreenFrame {
        Text("SPORTPRO G3", color = Forest, fontWeight = FontWeight.Black)
        Text("Hola, $userName", style = MaterialTheme.typography.headlineSmall)
        if (mode == SessionMode.RESTRICTED) {
            Notice("Tu cuenta está restringida. Necesitas un vínculo activo con tu padre o apoderado.", warning = true)
            Body("La aprobación del vínculo desde la aplicación aún no está disponible. Contacta a tu academia.")
        } else {
            Notice("Tu cuenta o tu acceso a la academia está pendiente de habilitación.", warning = true)
            Body("El flujo de solicitud y aprobación aún no está disponible en la aplicación. Contacta al administrador de tu academia y vuelve a iniciar sesión cuando se habilite tu acceso.")
            if (role == AppRole.COACH) {
                FirebaseAuth.getInstance().currentUser?.uid?.let { AccountIdentifier(it) }
            }
        }
        PrimaryAction("Cerrar sesión", onClick = onLogout)
    }
}

@Composable
private fun ScreenFor(
    id: Int,
    entry: NavBackStackEntry,
    role: AppRole?,
    userName: String,
    trainingSession: TrainingSession?,
    onTrainingSession: (TrainingSession) -> Unit,
    onTeamSelected: (AcademyTeam) -> Unit,
    onNavigate: (Int) -> Unit,
    onOpenLiveMatch: () -> Unit,
    onLogout: () -> Unit,
    onMessage: (String) -> Unit
) {
    when (id) {
        3 -> DashboardScreen(userName = userName, onNavigate = onNavigate)
        37 -> PlayerHomeScreen(userName = userName, onLogout = onLogout)
        38 -> ParentHomeScreen(userName = userName, onLogout = onLogout)
        39 -> AdminHomeScreen(userName = userName, onNavigate = onNavigate)
        28 -> CoachApprovalScreen(onNavigate = onNavigate)
        4, 5, 6, 7 -> TeamScreens(
            screen = id,
            selectedTeam = entry.teamArg(),
            canManageCoaches = role == AppRole.ADMIN,
            onTeamSelected = onTeamSelected,
            onNavigate = onNavigate
        )
        8, 9 -> TrainingScreens(
            screen = id,
            onNavigate = onNavigate,
            selectedSession = trainingSession,
            onSessionSelected = onTrainingSession
        )
        10, 12, 13, 14, 15, 16, 21 -> MatchScreens(
            screen = id,
            onNavigate = onNavigate,
            showUpcomingMatches = id == 12 && entry.matchArg() == null,
            onMatchSelected = onOpenLiveMatch
        )
        17, 18, 19 -> CommunityScreens(id)
        20 -> InboxScreen()
        11, 36 -> MatchScheduleScreen(preferredTeam = entry.teamArg(), onOpenMatch = {
            if (RoleRoutes.canNavigate(role, 12)) onOpenLiveMatch()
            else onMessage("Solo el entrenador puede abrir el operador.")
        })
    }
}
