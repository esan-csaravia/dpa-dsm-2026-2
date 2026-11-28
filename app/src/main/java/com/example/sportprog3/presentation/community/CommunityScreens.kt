package com.example.sportprog3.presentation.community

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sportprog3.data.remote.FirebaseMatchManager
import com.example.sportprog3.presentation.components.Avatar
import com.example.sportprog3.presentation.components.Badge
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.Eyebrow
import com.example.sportprog3.presentation.components.MockCard
import com.example.sportprog3.presentation.components.MockField
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.PlayerRow
import com.example.sportprog3.presentation.components.PrimaryAction
import com.example.sportprog3.presentation.components.ScreenFrame
import com.example.sportprog3.presentation.components.SecondaryAction
import com.example.sportprog3.presentation.components.SectionTitle
import com.example.sportprog3.presentation.components.SoftDivider
import com.example.sportprog3.ui.theme.Amber
import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.Mint
import com.example.sportprog3.ui.theme.Rose
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CommunityScreens(screen: Int) {
    ScreenFrame {
        when (screen) {
            17 -> CommunityFeed()
            18 -> OpenTrials()
            19 -> ModerationQueue()
        }
    }
}

// Data models for Screen 17
private data class CommunityPostItem(
    val id: String,
    val authorUid: String,
    val authorName: String,
    val teamName: String,
    val text: String,
    val dateText: String,
    val likesCount: Int = 0,
    val commentsCount: Int = 0
)

private data class PostCommentItem(
    val id: String,
    val authorName: String,
    val text: String,
    val dateText: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommunityFeed() {
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    val scope = rememberCoroutineScope()

    var posts by remember { mutableStateOf<List<CommunityPostItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var showNewPostDialog by remember { mutableStateOf(false) }
    var newPostText by remember { mutableStateOf("") }
    var publishing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var academyId by remember { mutableStateOf("academia-demo") }
    var userTeamName by remember { mutableStateOf("Los Cedros FC") }
    var userName by remember { mutableStateOf("Usuario") }

    // State for viewing/adding comments on a post
    var activePostIdForComments by remember { mutableStateOf<String?>(null) }
    var comments by remember { mutableStateOf<List<PostCommentItem>>(emptyList()) }
    var newCommentText by remember { mutableStateOf("") }
    var postingComment by remember { mutableStateOf(false) }

    // State for reporting a post
    var reportingPostId by remember { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("") }
    var submittingReport by remember { mutableStateOf(false) }

    val defaultPosts = remember {
        listOf(
            CommunityPostItem(
                id = "publicacion-demo",
                authorUid = "coach-uid",
                authorName = "Carlos Medina",
                teamName = "Los Cedros FC",
                text = "¡Gran esfuerzo del equipo en la fecha 5! Orgulloso de cómo lucharon hasta el final. 💚",
                dateText = "hace 2 h",
                likesCount = 24,
                commentsCount = 6
            ),
            CommunityPostItem(
                id = "publicacion-demo-2",
                authorUid = "admin-uid",
                authorName = "Academia Central",
                teamName = "Club verificado",
                text = "¡Sub-15, nos vemos este sábado! Confirma tu disponibilidad desde la convocatoria.",
                dateText = "hace 5 h",
                likesCount = 18,
                commentsCount = 3
            )
        )
    }

    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("usuarios").document(uid).get()
                .addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        val nom = doc.getString("nombre").orEmpty()
                        val ape = doc.getString("apellidos").orEmpty()
                        userName = if (nom.isNotBlank()) "$nom $ape".trim() else "Usuario"
                        academyId = doc.getString("academiaId").orEmpty().ifBlank { "academia-demo" }
                    }
                }
        }
    }

    DisposableEffect(academyId) {
        loading = true
        val listener = firestore.collection("academias").document(academyId)
            .collection("publicaciones")
            .addSnapshotListener { snapshot, error ->
                loading = false
                if (error == null && snapshot != null && !snapshot.isEmpty) {
                    val list = snapshot.documents.mapNotNull { doc ->
                        val state = doc.getString("estado") ?: "PUBLICADA"
                        if (state == "RETIRADA") return@mapNotNull null
                        val text = doc.getString("texto").orEmpty()
                        val author = doc.getString("autorNombrePublico").orEmpty().ifBlank { "Usuario de la comunidad" }
                        val team = doc.getString("equipoId").orEmpty().ifBlank { "Comunidad SportPro" }
                        val likes = (doc.getLong("likesCount") ?: 0L).toInt()
                        val comms = (doc.getLong("commentsCount") ?: 0L).toInt()
                        val created = doc.getTimestamp("creadoEn")
                        val dt = created?.let {
                            SimpleDateFormat("dd/MM · HH:mm", Locale.getDefault()).format(it.toDate())
                        } ?: "Reciente"
                        CommunityPostItem(doc.id, doc.getString("autorUid").orEmpty(), author, team, text, dt, likes, comms)
                    }
                    if (list.isNotEmpty()) posts = list
                } else {
                    if (posts.isEmpty()) posts = defaultPosts
                }
            }
        onDispose { listener.remove() }
    }

    // Load comments in real-time for active post
    DisposableEffect(activePostIdForComments) {
        val postId = activePostIdForComments
        if (postId == null) {
            onDispose {}
        } else {
            val listener = firestore.collection("academias").document(academyId)
                .collection("publicaciones").document(postId)
                .collection("comentarios")
                .addSnapshotListener { snapshot, error ->
                    if (error == null && snapshot != null) {
                        comments = snapshot.documents.mapNotNull { doc ->
                            val state = doc.getString("estado") ?: "PUBLICADO"
                            if (state == "RETIRADO") return@mapNotNull null
                            val author = doc.getString("autorNombrePublico").orEmpty().ifBlank { "Usuario" }
                            val text = doc.getString("texto").orEmpty()
                            val created = doc.getTimestamp("creadoEn")
                            val dt = created?.let {
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(it.toDate())
                            } ?: "Reciente"
                            PostCommentItem(doc.id, author, text, dt)
                        }
                    }
                }
            onDispose { listener.remove() }
        }
    }

    Eyebrow("COMUNIDAD SPORTPRO")
    SectionTitle("Lo que pasa en la cancha", "＋ Publicar")
    SecondaryAction("＋ Crear nueva publicación", onClick = { showNewPostDialog = true })

    statusMessage?.let { Notice(it, warning = it.contains("Error")) }

    val displayPosts = if (posts.isNotEmpty()) posts else defaultPosts

    displayPosts.forEach { post ->
        MockCard {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(post.authorName.take(2).uppercase())
                Column {
                    Text(post.authorName, fontWeight = FontWeight.Bold)
                    Body("${post.teamName} · ${post.dateText}")
                }
            }
            Text(post.text, style = MaterialTheme.typography.bodyLarge)
            Badge(post.teamName.uppercase())
            SoftDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TextButton(onClick = {
                        val newLikes = post.likesCount + 1
                        firestore.collection("academias").document(academyId)
                            .collection("publicaciones").document(post.id)
                            .update("likesCount", newLikes)
                    }) {
                        Text("♡ ${post.likesCount}")
                    }
                    TextButton(onClick = {
                        activePostIdForComments = if (activePostIdForComments == post.id) null else post.id
                    }) {
                        Text("◯ ${post.commentsCount} comentarios")
                    }
                }
                TextButton(onClick = {
                    reportingPostId = post.id
                    reportReason = ""
                }) {
                    Text("Reportar", color = Rose)
                }
            }

            if (activePostIdForComments == post.id) {
                SoftDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Comentarios:", fontWeight = FontWeight.Bold)
                    if (comments.isEmpty()) {
                        Body("Sé el primero en comentar.")
                    } else {
                        comments.forEach { comment ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(comment.authorName, fontWeight = FontWeight.SemiBold)
                                Text(comment.text, modifier = Modifier.weight(1f))
                                Text(comment.dateText, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newCommentText,
                            onValueChange = { newCommentText = it },
                            placeholder = { Text("Escribe un comentario...") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(
                            enabled = newCommentText.isNotBlank() && !postingComment,
                            onClick = {
                                postingComment = true
                                val uid = auth.currentUser?.uid ?: "user-demo"
                                val commentMap = mapOf(
                                    "autorUid" to uid,
                                    "autorNombrePublico" to userName,
                                    "texto" to newCommentText.trim(),
                                    "estado" to "PUBLICADO",
                                    "creadoEn" to Timestamp.now()
                                )
                                firestore.collection("academias").document(academyId)
                                    .collection("publicaciones").document(post.id)
                                    .collection("comentarios")
                                    .add(commentMap)
                                    .addOnSuccessListener {
                                        postingComment = false
                                        newCommentText = ""
                                        val newCount = post.commentsCount + 1
                                        firestore.collection("academias").document(academyId)
                                            .collection("publicaciones").document(post.id)
                                            .update("commentsCount", newCount)
                                        comments = comments + PostCommentItem("c-${System.currentTimeMillis()}", userName, commentMap["texto"] as String, "Ahora")
                                    }
                                    .addOnFailureListener {
                                        postingComment = false
                                    }
                            }
                        ) {
                            Text("Enviar")
                        }
                    }
                }
            }
        }
    }

    Notice("Las fotos de menores solo se publican con autorización de su apoderado.")

    if (showNewPostDialog) {
        AlertDialog(
            onDismissRequest = { if (!publishing) showNewPostDialog = false },
            title = { Text("Nueva publicación") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Comparte novedades con tu equipo:")
                    OutlinedTextField(
                        value = newPostText,
                        onValueChange = { newPostText = it },
                        placeholder = { Text("¿Qué pasa en la cancha?...") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newPostText.isNotBlank() && !publishing,
                    onClick = {
                        publishing = true
                        val uid = auth.currentUser?.uid ?: "user-demo"
                        val postData = mapOf(
                            "equipoId" to userTeamName,
                            "autorUid" to uid,
                            "autorNombrePublico" to userName,
                            "alcance" to "EQUIPO",
                            "texto" to newPostText.trim(),
                            "estado" to "PUBLICADA",
                            "likesCount" to 0,
                            "commentsCount" to 0,
                            "creadoEn" to Timestamp.now()
                        )
                        firestore.collection("academias").document(academyId)
                            .collection("publicaciones")
                            .add(postData)
                            .addOnSuccessListener {
                                publishing = false
                                newPostText = ""
                                showNewPostDialog = false
                                statusMessage = "Publicación compartida correctamente."
                            }
                            .addOnFailureListener { err ->
                                publishing = false
                                statusMessage = "Error al publicar: ${err.localizedMessage}"
                            }
                    }
                ) {
                    Text(if (publishing) "Publicando..." else "Publicar")
                }
            },
            dismissButton = {
                TextButton(enabled = !publishing, onClick = { showNewPostDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (reportingPostId != null) {
        AlertDialog(
            onDismissRequest = { if (!submittingReport) reportingPostId = null },
            title = { Text("Reportar publicación") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Describe el motivo del reporte:")
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        placeholder = { Text("Ej: lenguaje inapropiado, spam, etc.") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reportReason.isNotBlank() && !submittingReport,
                    onClick = {
                        submittingReport = true
                        val uid = auth.currentUser?.uid ?: "user-demo"
                        val pId = reportingPostId ?: ""
                        val reportData = mapOf(
                            "reportadoPor" to uid,
                            "tipo" to "PUBLICACION",
                            "referencia" to "academias/$academyId/publicaciones/$pId",
                            "motivo" to reportReason.trim(),
                            "estado" to "PENDIENTE",
                            "creadoEn" to Timestamp.now()
                        )
                        firestore.collection("academias").document(academyId)
                            .collection("reportes")
                            .add(reportData)
                            .addOnSuccessListener {
                                submittingReport = false
                                reportingPostId = null
                                statusMessage = "Reporte enviado a los moderadores."
                            }
                            .addOnFailureListener {
                                submittingReport = false
                                reportingPostId = null
                            }
                    }
                ) {
                    Text(if (submittingReport) "Enviando..." else "Enviar reporte")
                }
            },
            dismissButton = {
                TextButton(enabled = !submittingReport, onClick = { reportingPostId = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

// Data models for Screen 18
private data class TryoutNoticeItem(
    val id: String,
    val academyId: String,
    val academyName: String,
    val teamId: String,
    val title: String,
    val description: String,
    val category: String,
    val positionsText: String,
    val dateText: String,
    val location: String,
    val warningText: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpenTrials() {
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    val scope = rememberCoroutineScope()

    var tryouts by remember { mutableStateOf<List<TryoutNoticeItem>>(emptyList()) }
    var userApplications by remember { mutableStateOf<Set<String>>(emptySet()) }
    var searchQuery by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var academyId by remember { mutableStateOf("academia-demo") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var showCreateTryoutDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newDescription by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf("Sub-15") }
    var newPositions by remember { mutableStateOf("Todas") }
    var newLocation by remember { mutableStateOf("Lima, Perú") }
    var creatingTryout by remember { mutableStateOf(false) }

    var reportingTryoutId by remember { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("") }
    var submittingReport by remember { mutableStateOf(false) }

    val defaultTryouts = remember {
        listOf(
            TryoutNoticeItem(
                id = "prueba-publicada-demo",
                academyId = "academia-demo",
                academyName = "Academia Central",
                teamId = "los-cedros",
                title = "Convocatoria Sub-15 · Academia Central",
                description = "Buscamos: defensas y mediocampistas para incorporarse al plantel principal.",
                category = "Sub-15",
                positionsText = "Defensas y mediocampistas",
                dateText = "Sáb. 26 sep · 09:00",
                location = "San Borja, Lima",
                warningText = "SportPro nunca solicita pagos ni depósitos."
            ),
            TryoutNoticeItem(
                id = "prueba-publicada-demo-2",
                academyId = "academia-demo",
                academyName = "Unión Miraflores",
                teamId = "los-cedros-b",
                title = "Pruebas formativas · Unión Miraflores",
                description = "Buscamos arqueros y laterales categoría Sub-13.",
                category = "Sub-13",
                positionsText = "Arqueros y laterales",
                dateText = "Dom. 27 sep · 10:30",
                location = "Miraflores, Lima",
                warningText = "SportPro nunca solicita pagos ni depósitos."
            )
        )
    }

    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("usuarios").document(uid).get()
                .addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        academyId = doc.getString("academiaId").orEmpty().ifBlank { "academia-demo" }
                    }
                }

            firestore.collectionGroup("solicitudesDemo")
                .whereEqualTo("jugadorUid", uid)
                .get()
                .addOnSuccessListener { snapshot ->
                    userApplications = snapshot.documents.mapNotNull { it.getString("equipoId") ?: it.reference.parent.parent?.id }.toSet()
                }
        }
    }

    DisposableEffect(Unit) {
        loading = true
        val listener = firestore.collection("avisosPruebas")
            .whereEqualTo("estado", "PUBLICADO")
            .addSnapshotListener { snapshot, error ->
                loading = false
                if (error == null && snapshot != null && !snapshot.isEmpty) {
                    tryouts = snapshot.documents.map { doc ->
                        val title = doc.getString("titulo").orEmpty()
                        val academyName = doc.getString("academiaNombre").orEmpty().ifBlank { "Club verificado" }
                        val desc = doc.getString("descripcion").orEmpty()
                        val cat = doc.getString("categoria").orEmpty().ifBlank { "Sub-15" }
                        val posList = (doc.get("posiciones") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                        val posStr = if (posList.isNotEmpty()) posList.joinToString(", ") else "Todas"
                        val loc = doc.getString("ubicacion").orEmpty().ifBlank { doc.getString("zona").orEmpty() }
                        val warn = doc.getString("advertencia").orEmpty()
                        val created = doc.getTimestamp("fecha")
                        val dt = created?.let {
                            SimpleDateFormat("dd/MM · HH:mm", Locale.getDefault()).format(it.toDate())
                        } ?: "Próximamente"
                        TryoutNoticeItem(
                            id = doc.id,
                            academyId = doc.getString("academiaId").orEmpty().ifBlank { "academia-demo" },
                            academyName = academyName,
                            teamId = doc.getString("equipoId").orEmpty().ifBlank { "los-cedros" },
                            title = title,
                            description = desc,
                            category = cat,
                            positionsText = posStr,
                            dateText = dt,
                            location = loc.ifBlank { "Lima, Perú" },
                            warningText = warn
                        )
                    }
                } else {
                    if (tryouts.isEmpty()) tryouts = defaultTryouts
                }
            }
        onDispose { listener.remove() }
    }

    Eyebrow("OPORTUNIDADES VERIFICADAS")
    SectionTitle("Pruebas abiertas", "＋ Publicar")
    SecondaryAction("＋ Publicar aviso de prueba", onClick = { showCreateTryoutDialog = true })

    Body("Encuentra una oportunidad que se ajuste a ti.")

    OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("Buscar por ubicación o palabra clave") },
        placeholder = { Text("Ej: San Borja, Sub-15, arquero...") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Badge("Categoría · Sub-15")
        Badge("Posición · Todas")
        Badge("Fecha · Próximas")
    }

    statusMessage?.let { Notice(it, warning = it.contains("Error")) }

    val rawTryouts = if (tryouts.isNotEmpty()) tryouts else defaultTryouts
    val filteredTryouts = rawTryouts.filter {
        searchQuery.isBlank() ||
            it.title.contains(searchQuery, ignoreCase = true) ||
            it.location.contains(searchQuery, ignoreCase = true) ||
            it.category.contains(searchQuery, ignoreCase = true) ||
            it.positionsText.contains(searchQuery, ignoreCase = true)
    }

    if (filteredTryouts.isEmpty()) {
        Notice("No se encontraron convocatorias que coincidan con tu búsqueda.")
    } else {
        filteredTryouts.forEach { tryout ->
            val hasApplied = userApplications.contains(tryout.teamId) || userApplications.contains(tryout.id)
            MockCard {
                Badge("CLUB VERIFICADO", color = Mint, textColor = Forest)
                Text(tryout.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Body("Buscamos: ${tryout.positionsText} · Categoría ${tryout.category}")
                Body("${tryout.dateText} · ${tryout.location}")
                if (tryout.description.isNotBlank()) Body(tryout.description)

                SoftDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasApplied) {
                        Badge("Solicitud enviada", color = Mint)
                    } else {
                        Button(
                            onClick = {
                                val uid = auth.currentUser?.uid ?: "user-demo"
                                val reqData = mapOf(
                                    "jugadorUid" to uid,
                                    "nombreDeportivo" to "Jugador interesado",
                                    "estado" to "SOLICITADA",
                                    "solicitadoPor" to uid,
                                    "solicitadoEn" to Timestamp.now(),
                                    "resueltoPor" to null,
                                    "resueltoEn" to null
                                )
                                firestore.collection("academias").document(tryout.academyId)
                                    .collection("equipos").document(tryout.teamId)
                                    .collection("solicitudesDemo").document(uid)
                                    .set(reqData)
                                    .addOnSuccessListener {
                                        userApplications = userApplications + tryout.teamId
                                        statusMessage = "¡Postulación enviada a ${tryout.academyName}!"
                                    }
                                    .addOnFailureListener { err ->
                                        statusMessage = "Error al postular: ${err.localizedMessage}"
                                    }
                            }
                        ) {
                            Text("Postularme / Solicitar prueba")
                        }
                    }

                    TextButton(onClick = {
                        reportingTryoutId = tryout.id
                        reportReason = ""
                    }) {
                        Text("Reportar", color = Rose)
                    }
                }
            }
        }
    }

    Notice("SportPro nunca solicita pagos, depósitos ni datos bancarios para una prueba. Reporta cualquier aviso sospechoso.", warning = true)

    if (showCreateTryoutDialog) {
        AlertDialog(
            onDismissRequest = { if (!creatingTryout) showCreateTryoutDialog = false },
            title = { Text("Publicar aviso de prueba") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Título de la convocatoria") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newCategory,
                        onValueChange = { newCategory = it },
                        label = { Text("Categoría (ej: Sub-15)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPositions,
                        onValueChange = { newPositions = it },
                        label = { Text("Posiciones buscadas") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newLocation,
                        onValueChange = { newLocation = it },
                        label = { Text("Ubicación / Lugar") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newDescription,
                        onValueChange = { newDescription = it },
                        label = { Text("Detalles adicionales") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newTitle.isNotBlank() && !creatingTryout,
                    onClick = {
                        creatingTryout = true
                        val docRef = firestore.collection("avisosPruebas").document()
                        val tryoutData = mapOf(
                            "id" to docRef.id,
                            "academiaId" to academyId,
                            "academiaNombre" to "Academia SportPro",
                            "equipoId" to "los-cedros",
                            "titulo" to newTitle.trim(),
                            "descripcion" to newDescription.trim(),
                            "categoria" to newCategory.trim(),
                            "posiciones" to listOf(newPositions.trim()),
                            "fecha" to Timestamp.now(),
                            "ubicacion" to newLocation.trim(),
                            "zona" to newLocation.trim(),
                            "estado" to "PUBLICADO",
                            "veracidadAceptada" to true,
                            "advertencia" to "No realizar depósitos ni compartir información bancaria.",
                            "venceEn" to Timestamp(Date(System.currentTimeMillis() + 30L * 24 * 3600 * 1000))
                        )
                        docRef.set(tryoutData)
                            .addOnSuccessListener {
                                creatingTryout = false
                                showCreateTryoutDialog = false
                                newTitle = ""
                                newDescription = ""
                                statusMessage = "Convocatoria de prueba publicada correctamente."
                            }
                            .addOnFailureListener { err ->
                                creatingTryout = false
                                statusMessage = "Error al publicar: ${err.localizedMessage}"
                            }
                    }
                ) {
                    Text(if (creatingTryout) "Publicando..." else "Publicar aviso")
                }
            },
            dismissButton = {
                TextButton(enabled = !creatingTryout, onClick = { showCreateTryoutDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (reportingTryoutId != null) {
        AlertDialog(
            onDismissRequest = { if (!submittingReport) reportingTryoutId = null },
            title = { Text("Reportar aviso de prueba") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Motivo del reporte:")
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        placeholder = { Text("Ej: solicita depósito o información sospechosa") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reportReason.isNotBlank() && !submittingReport,
                    onClick = {
                        submittingReport = true
                        val uid = auth.currentUser?.uid ?: "user-demo"
                        val tId = reportingTryoutId ?: ""
                        val reportData = mapOf(
                            "reportadoPor" to uid,
                            "tipo" to "AVISO_PRUEBA",
                            "referencia" to "avisosPruebas/$tId",
                            "motivo" to reportReason.trim(),
                            "estado" to "PENDIENTE",
                            "creadoEn" to Timestamp.now()
                        )
                        firestore.collection("academias").document(academyId)
                            .collection("reportes")
                            .add(reportData)
                            .addOnSuccessListener {
                                submittingReport = false
                                reportingTryoutId = null
                                statusMessage = "Aviso reportado a moderación."
                            }
                            .addOnFailureListener {
                                submittingReport = false
                                reportingTryoutId = null
                            }
                    }
                ) {
                    Text(if (submittingReport) "Enviando..." else "Enviar reporte")
                }
            },
            dismissButton = {
                TextButton(enabled = !submittingReport, onClick = { reportingTryoutId = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

// Data models for Screen 19
private data class ModerationReportItem(
    val id: String,
    val reportedBy: String,
    val type: String,
    val reference: String,
    val reason: String,
    val state: String,
    val createdText: String,
    val decisionId: String? = null
)

private data class ModerationDecisionItem(
    val id: String,
    val title: String,
    val detail: String,
    val stateText: String
)

@Composable
private fun ModerationQueue() {
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }
    val scope = rememberCoroutineScope()

    var reports by remember { mutableStateOf<List<ModerationReportItem>>(emptyList()) }
    var decisions by remember { mutableStateOf<List<ModerationDecisionItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var academyId by remember { mutableStateOf("academia-demo") }
    var filterState by remember { mutableStateOf("Pendientes") }
    var actionMessage by remember { mutableStateOf<String?>(null) }
    var processingId by remember { mutableStateOf<String?>(null) }

    val defaultReports = remember {
        listOf(
            ModerationReportItem(
                id = "reporte-pendiente",
                reportedBy = "guardian-uid",
                type = "AVISO_PRUEBA",
                reference = "avisosPruebas/prueba-publicada-demo",
                reason = "Solicitud de depósito para reservar vacante.",
                state = "PENDIENTE",
                createdText = "hace 12 min"
            ),
            ModerationReportItem(
                id = "reporte-demo-comentario",
                reportedBy = "player-uid",
                type = "COMENTARIO",
                reference = "academias/academia-demo/publicaciones/publicacion-demo/comentarios/1",
                reason = "Lenguaje inapropiado y agresivo en comentarios.",
                state = "PENDIENTE",
                createdText = "hace 34 min"
            )
        )
    }

    val defaultDecisions = remember {
        listOf(
            ModerationDecisionItem("d1", "Aviso retirado", "Decisión de C. Medina · hoy 09:14", "Resuelto"),
            ModerationDecisionItem("d2", "Reporte descartado", "Decisión de A. Ruiz · ayer 16:48", "Resuelto")
        )
    }

    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("usuarios").document(uid).get()
                .addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        academyId = doc.getString("academiaId").orEmpty().ifBlank { "academia-demo" }
                    }
                }
        }
    }

    DisposableEffect(academyId) {
        loading = true
        val repListener = firestore.collection("academias").document(academyId)
            .collection("reportes")
            .addSnapshotListener { snapshot, error ->
                loading = false
                if (error == null && snapshot != null && !snapshot.isEmpty) {
                    reports = snapshot.documents.map { doc ->
                        val repBy = doc.getString("reportadoPor").orEmpty()
                        val type = doc.getString("tipo").orEmpty().ifBlank { "CONTENIDO" }
                        val ref = doc.getString("referencia").orEmpty()
                        val reason = doc.getString("motivo").orEmpty().ifBlank { "Sin motivo" }
                        val st = doc.getString("estado").orEmpty().ifBlank { "PENDIENTE" }
                        val created = doc.getTimestamp("creadoEn")
                        val dt = created?.let {
                            SimpleDateFormat("dd/MM · HH:mm", Locale.getDefault()).format(it.toDate())
                        } ?: "Reciente"
                        val decId = doc.getString("decisionId")
                        ModerationReportItem(doc.id, repBy, type, ref, reason, st, dt, decId)
                    }
                } else {
                    if (reports.isEmpty()) reports = defaultReports
                }
            }

        val decListener = firestore.collection("academias").document(academyId)
            .collection("decisionesModeracion")
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null && !snapshot.isEmpty) {
                    decisions = snapshot.documents.map { doc ->
                        val action = doc.getString("accion").orEmpty().ifBlank { "Decisión" }
                        val reason = doc.getString("motivo").orEmpty()
                        val created = doc.getTimestamp("fecha")
                        val dt = created?.let {
                            SimpleDateFormat("dd/MM · HH:mm", Locale.getDefault()).format(it.toDate())
                        } ?: "Reciente"
                        ModerationDecisionItem(doc.id, action.replace("_", " "), "$reason · $dt", "Resuelto")
                    }
                } else {
                    if (decisions.isEmpty()) decisions = defaultDecisions
                }
            }

        onDispose {
            repListener.remove()
            decListener.remove()
        }
    }

    val displayReports = if (reports.isNotEmpty()) reports else defaultReports
    val displayDecisions = if (decisions.isNotEmpty()) decisions else defaultDecisions

    val pendingCount = displayReports.count { it.state == "PENDIENTE" }

    Eyebrow("PANEL DE ADMINISTRACIÓN")
    SectionTitle("Centro de moderación", "$pendingCount pendientes")

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { filterState = "Pendientes" }) {
            Badge(
                "Pendientes · $pendingCount",
                color = if (filterState == "Pendientes") Mint else Color.LightGray,
                textColor = Forest
            )
        }
        TextButton(onClick = { filterState = "Resueltos" }) {
            Badge(
                "Resueltos",
                color = if (filterState == "Resueltos") Mint else Color.LightGray,
                textColor = Forest
            )
        }
    }

    actionMessage?.let { Notice(it, warning = it.contains("error", ignoreCase = true)) }

    val filteredList = displayReports.filter {
        if (filterState == "Pendientes") it.state == "PENDIENTE" else it.state == "RESUELTO"
    }

    if (filteredList.isEmpty()) {
        Notice("No hay reportes ${filterState.lowercase()} en esta cola.")
    } else {
        filteredList.forEach { report ->
            val isProcessing = processingId == report.id
            MockCard {
                Badge(report.type, color = Rose, textColor = Color.White)
                Text("Reporte ID: ${report.id.take(12)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Body("Motivo: ${report.reason} · ${report.createdText}")
                if (report.reference.isNotBlank()) {
                    Body("Referencia: ${report.reference}")
                }
                SoftDivider()

                if (report.state == "PENDIENTE") {
                    Notice("Contenido revisado: evaluado por la administración.", warning = true)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isProcessing,
                            onClick = {
                                resolveReport(
                                    report = report,
                                    action = "DESCARTAR_REPORTE",
                                    auth = auth,
                                    firestore = firestore,
                                    academyId = academyId,
                                    onStart = { processingId = report.id },
                                    onSuccess = {
                                        processingId = null
                                        actionMessage = "Reporte descartado."
                                    },
                                    onError = { err ->
                                        processingId = null
                                        actionMessage = "Error: $err"
                                    }
                                )
                            }
                        ) {
                            Text("Descartar")
                        }

                        Button(
                            enabled = !isProcessing,
                            onClick = {
                                resolveReport(
                                    report = report,
                                    action = if (report.type == "AVISO_PRUEBA") "ELIMINAR_AVISO" else "RETIRAR_CONTENIDO",
                                    auth = auth,
                                    firestore = firestore,
                                    academyId = academyId,
                                    onStart = { processingId = report.id },
                                    onSuccess = {
                                        processingId = null
                                        actionMessage = "Contenido retirado correctamente."
                                    },
                                    onError = { err ->
                                        processingId = null
                                        actionMessage = "Error: $err"
                                    }
                                )
                            }
                        ) {
                            Text("Eliminar / Retirar", color = Color.White)
                        }
                    }
                } else {
                    Badge("RESUELTO", color = Mint, textColor = Forest)
                }
            }
        }
    }

    SectionTitle("Registro reciente")
    MockCard {
        displayDecisions.forEachIndexed { idx, item ->
            PlayerRow("✓", item.title, item.detail, item.stateText, Mint)
            if (idx < displayDecisions.lastIndex) SoftDivider()
        }
    }
    Body("Cada decisión conserva moderador, fecha y motivo.")
}

private fun resolveReport(
    report: ModerationReportItem,
    action: String,
    auth: FirebaseAuth,
    firestore: FirebaseFirestore,
    academyId: String,
    onStart: () -> Unit,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    onStart()
    val uid = auth.currentUser?.uid ?: "admin-demo"
    val decisionRef = firestore.collection("academias").document(academyId)
        .collection("decisionesModeracion").document()

    val decisionData = mapOf(
        "id" to decisionRef.id,
        "reporteId" to report.id,
        "accion" to action,
        "motivo" to "Resolución ejecutada desde el centro de moderación",
        "administradorUid" to uid,
        "fecha" to Timestamp.now(),
        "referenciaEvidencia" to report.reference
    )

    decisionRef.set(decisionData)
        .addOnSuccessListener {
            firestore.collection("academias").document(academyId)
                .collection("reportes").document(report.id)
                .update(
                    mapOf(
                        "estado" to "RESUELTO",
                        "decisionId" to decisionRef.id
                    )
                )

            if (action == "RETIRAR_CONTENIDO" || action == "ELIMINAR_AVISO") {
                if (report.reference.startsWith("avisosPruebas/")) {
                    val tryoutId = report.reference.removePrefix("avisosPruebas/")
                    firestore.collection("avisosPruebas").document(tryoutId)
                        .update("estado", "RETIRADO")
                } else if (report.reference.contains("/publicaciones/")) {
                    val postPath = report.reference
                    firestore.document(postPath).update("estado", "RETIRADA")
                }
            }
            onSuccess()
        }
        .addOnFailureListener { err ->
            onError(err.localizedMessage ?: "Error desconocido")
        }
}
