package com.example.sportprog3.presentation.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sportprog3.presentation.components.Badge
import com.example.sportprog3.presentation.components.Body
import com.example.sportprog3.presentation.components.Eyebrow
import com.example.sportprog3.presentation.components.MockCard
import com.example.sportprog3.presentation.components.Notice
import com.example.sportprog3.presentation.components.ScreenFrame
import com.example.sportprog3.presentation.components.SecondaryAction
import com.example.sportprog3.presentation.components.SectionTitle
import com.example.sportprog3.presentation.components.SoftDivider
import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.Mint
import com.example.sportprog3.ui.theme.Rose
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class InboxNoticeItem(
    val id: String,
    val isAnnouncement: Boolean,
    val timeText: String,
    val title: String,
    val message: String,
    val reference: String,
    val isRead: Boolean,
    val timestamp: Timestamp? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen() {
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }

    var userNotices by remember { mutableStateOf<List<InboxNoticeItem>>(emptyList()) }
    var academyAnnouncements by remember { mutableStateOf<List<InboxNoticeItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var academyId by remember { mutableStateOf("academia-demo") }
    var teamName by remember { mutableStateOf("LOS CEDROS FC") }
    var userRole by remember { mutableStateOf("") }

    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showNewAnnouncementDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newMessage by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf("GENERAL") }
    var postingAnnouncement by remember { mutableStateOf(false) }

    val defaultNotices = remember {
        listOf(
            InboxNoticeItem("d1", false, "Hoy · 09:15", "Convocatoria publicada", "Confirma tu disponibilidad para el partido del sábado.", "convocatorias/1", false),
            InboxNoticeItem("d2", false, "Hoy · 08:30", "Cambio de horario", "El entrenamiento del martes pasa a las 18:00.", "entrenamientos/1", false),
            InboxNoticeItem("d3", true, "Ayer · 19:05", "Resumen del partido", "La crónica de la fecha 5 ya está aprobada.", "resumenes/1", true),
            InboxNoticeItem("d4", false, "Lun · 16:40", "Mensualidad pendiente", "Septiembre figura como pendiente (simulado).", "mensualidades/1", true),
            InboxNoticeItem("d5", false, "Sáb · 18:22", "Asistencia registrada", "Fuiste marcado como presente el 12/09.", "asistencia/1", true)
        )
    }

    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("usuarios").document(uid).get()
                .addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        academyId = doc.getString("academiaId").orEmpty().ifBlank { "academia-demo" }
                        userRole = doc.getString("rol").orEmpty()
                    }
                }
        }
    }

    DisposableEffect(academyId) {
        val uid = auth.currentUser?.uid
        var userNoticesListener: ListenerRegistration? = null

        if (uid != null) {
            userNoticesListener = firestore.collection("usuarios").document(uid)
                .collection("avisosInternos")
                .addSnapshotListener { snapshot, error ->
                    if (error == null && snapshot != null && !snapshot.isEmpty) {
                        userNotices = snapshot.documents.map { doc ->
                            val title = doc.getString("titulo").orEmpty().ifBlank { "Aviso interno" }
                            val msg = doc.getString("contexto").orEmpty().ifBlank { doc.getString("mensaje").orEmpty() }
                            val ref = doc.getString("referencia").orEmpty()
                            val leido = doc.getTimestamp("leidoEn") != null
                            val received = doc.getTimestamp("recibidoEn")
                            val timeStr = received?.let {
                                SimpleDateFormat("dd/MM · HH:mm", Locale.getDefault()).format(it.toDate())
                            } ?: "Reciente"
                            InboxNoticeItem(doc.id, false, timeStr, title, msg, ref, leido, received)
                        }
                    }
                }
        }

        val announcementsListener = firestore.collection("academias").document(academyId)
            .collection("anuncios")
            .addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null && !snapshot.isEmpty) {
                    academyAnnouncements = snapshot.documents.map { doc ->
                        val title = doc.getString("titulo").orEmpty().ifBlank { "Anuncio de la academia" }
                        val msg = doc.getString("mensaje").orEmpty()
                        val created = doc.getTimestamp("creadoEn")
                        val timeStr = created?.let {
                            SimpleDateFormat("dd/MM · HH:mm", Locale.getDefault()).format(it.toDate())
                        } ?: "Anuncio"
                        InboxNoticeItem(doc.id, true, timeStr, title, msg, "", true, created)
                    }
                }
            }

        loading = false
        onDispose {
            userNoticesListener?.remove()
            announcementsListener.remove()
        }
    }

    val combinedList = (userNotices + academyAnnouncements)
        .sortedByDescending { it.timestamp?.seconds ?: 0L }

    val displayItems = if (combinedList.isNotEmpty()) combinedList else defaultNotices
    val unreadCount = displayItems.count { !it.isRead }

    ScreenFrame {
        Eyebrow(teamName)
        SectionTitle(
            "Avisos para ti",
            if (unreadCount > 0) "Marcar todos leídos ($unreadCount)" else null
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryAction("✓ Marcar leídos", onClick = {
                val uid = auth.currentUser?.uid ?: return@SecondaryAction
                val unreadDocs = userNotices.filter { !it.isRead }
                if (unreadDocs.isNotEmpty()) {
                    val batch = firestore.batch()
                    unreadDocs.forEach { notice ->
                        val ref = firestore.collection("usuarios").document(uid)
                            .collection("avisosInternos").document(notice.id)
                        batch.update(ref, "leidoEn", Timestamp.now())
                    }
                    batch.commit().addOnSuccessListener {
                        statusMessage = "Todos los avisos marcados como leídos."
                    }
                } else {
                    statusMessage = "Todos tus avisos ya están leídos."
                }
            })

            if (userRole in setOf("Entrenador", "Administrador")) {
                SecondaryAction("＋ Publicar anuncio", onClick = { showNewAnnouncementDialog = true })
            }
        }

        statusMessage?.let { Notice(it) }

        displayItems.forEach { item ->
            NotificationItem(
                time = item.timeText,
                title = item.title,
                message = item.message,
                isAnnouncement = item.isAnnouncement,
                isRead = item.isRead,
                onMarkRead = {
                    val uid = auth.currentUser?.uid
                    if (uid != null && !item.isRead && !item.isAnnouncement) {
                        firestore.collection("usuarios").document(uid)
                            .collection("avisosInternos").document(item.id)
                            .update("leidoEn", Timestamp.now())
                    }
                }
            )
        }

        Notice("Los avisos solo llegan a personas vinculadas con el equipo. Notificaciones push contempladas con Firebase Cloud Messaging.")
    }

    if (showNewAnnouncementDialog) {
        AlertDialog(
            onDismissRequest = { if (!postingAnnouncement) showNewAnnouncementDialog = false },
            title = { Text("Nuevo anuncio oficial") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Título del anuncio") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newMessage,
                        onValueChange = { newMessage = it },
                        label = { Text("Mensaje") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newTitle.isNotBlank() && newMessage.isNotBlank() && !postingAnnouncement,
                    onClick = {
                        postingAnnouncement = true
                        val uid = auth.currentUser?.uid ?: "user-demo"
                        val data = mapOf(
                            "equipoId" to "los-cedros",
                            "tipo" to newType,
                            "titulo" to newTitle.trim(),
                            "mensaje" to newMessage.trim(),
                            "creadoPor" to uid,
                            "creadoEn" to Timestamp.now(),
                            "editadoPor" to uid,
                            "editadoEn" to Timestamp.now()
                        )
                        firestore.collection("academias").document(academyId)
                            .collection("anuncios")
                            .add(data)
                            .addOnSuccessListener {
                                postingAnnouncement = false
                                showNewAnnouncementDialog = false
                                newTitle = ""
                                newMessage = ""
                                statusMessage = "Anuncio publicado a la academia."
                            }
                            .addOnFailureListener { err ->
                                postingAnnouncement = false
                                statusMessage = "Error al publicar anuncio: ${err.localizedMessage}"
                            }
                    }
                ) {
                    Text(if (postingAnnouncement) "Publicando..." else "Publicar")
                }
            },
            dismissButton = {
                TextButton(enabled = !postingAnnouncement, onClick = { showNewAnnouncementDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun NotificationItem(
    time: String,
    title: String,
    message: String,
    isAnnouncement: Boolean = false,
    isRead: Boolean = true,
    onMarkRead: () -> Unit = {}
) {
    MockCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Eyebrow(time, Forest)
            if (!isRead) {
                Badge("NUEVO", color = Rose, textColor = Color.White)
            } else if (isAnnouncement) {
                Badge("ANUNCIO", color = Mint, textColor = Forest)
            }
        }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Body(message)
        SoftDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Abrir detalle  →", color = Forest, style = MaterialTheme.typography.labelLarge)
            if (!isRead) {
                TextButton(onClick = onMarkRead) {
                    Text("Marcar leído", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
