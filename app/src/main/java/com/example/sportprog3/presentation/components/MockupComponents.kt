package com.example.sportprog3.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sportprog3.ui.theme.Amber
import com.example.sportprog3.ui.theme.Forest
import com.example.sportprog3.ui.theme.Ink
import com.example.sportprog3.ui.theme.Line
import com.example.sportprog3.ui.theme.Mint
import com.example.sportprog3.ui.theme.Muted
import com.example.sportprog3.ui.theme.Paper
import com.example.sportprog3.ui.theme.Pitch
import com.example.sportprog3.ui.theme.Rose

@Composable
fun ScreenFrame(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) { content() }
}

@Composable
fun SectionTitle(title: String, trailing: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .background(Pitch, RoundedCornerShape(2.dp))
            )
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Ink)
        }
        trailing?.let {
            Text(it, style = MaterialTheme.typography.labelLarge, color = Pitch, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun MockCard(
    modifier: Modifier = Modifier,
    containerColor: Color = Color.White,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = if (containerColor == Color.White) BorderStroke(1.dp, Line) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = if (containerColor == Color.White) 2.dp else 0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) { content() }
    }
}

@Composable
fun Eyebrow(text: String, color: Color = Muted) {
    Text(
        text.uppercase(),
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp
    )
}

@Composable
fun Body(text: String, color: Color = Muted) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color, lineHeight = 20.sp)
}

@Composable
fun Badge(
    text: String,
    color: Color = Mint,
    textColor: Color = Forest,
    icon: ImageVector? = null
) {
    Surface(color = color, shape = RoundedCornerShape(50)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            icon?.let {
                Icon(it, contentDescription = null, tint = textColor, modifier = Modifier.size(14.dp))
            }
            Text(
                text,
                color = textColor,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PrimaryAction(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit = {}
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Forest,
            contentColor = Color.White
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) }
            Text(text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
fun SecondaryAction(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit = {}
) {
    TextButton(onClick = onClick, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text, color = Forest, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            icon?.let { Icon(it, contentDescription = null, tint = Forest, modifier = Modifier.size(16.dp)) }
        }
    }
}

@Composable
fun MockField(label: String, value: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = {},
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        readOnly = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Pitch,
            unfocusedBorderColor = Line,
            focusedLabelColor = Pitch,
            unfocusedLabelColor = Muted
        )
    )
}

@Composable
fun Avatar(initials: String, modifier: Modifier = Modifier, background: Color = Mint, foreground: Color = Forest) {
    Box(
        modifier = modifier.size(50.dp).background(background, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(initials, color = foreground, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun PlayerRow(
    number: String,
    name: String,
    detail: String,
    state: String? = null,
    stateColor: Color = Mint
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(color = Mint, shape = RoundedCornerShape(12.dp)) {
            Text(
                number,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                color = Forest,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleMedium
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(name, color = Ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
            Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        state?.let { Badge(it, color = stateColor) }
    }
}

@Composable
fun Metric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Forest,
    labelColor: Color = Muted
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        Text(value, color = valueColor, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
        Text(label, color = labelColor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SoftDivider() {
    Spacer(modifier = Modifier.fillMaxWidth().height(1.dp).background(Line))
}

@Composable
fun Notice(text: String, warning: Boolean = false) {
    Surface(
        color = if (warning) Amber else Mint,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (warning) Color(0xFFFCD34D) else Color(0xFFBFDBFE))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                if (warning) Icons.Default.Warning else Icons.Default.Info,
                contentDescription = null,
                tint = if (warning) Color(0xFFB45309) else Forest,
                modifier = Modifier.size(20.dp)
            )
            Text(text, color = Ink, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun AccountIdentifier(uid: String) {
    val clipboard = LocalClipboardManager.current
    MockCard {
        Eyebrow("Identificador de entrenador")
        Body("Compártelo con el administrador si necesita habilitar tu acceso pendiente.")
        Text(uid, style = MaterialTheme.typography.bodyMedium, color = Ink, fontWeight = FontWeight.SemiBold)
        Button(
            onClick = { clipboard.setText(AnnotatedString(uid)) },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Forest)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Copiar identificador", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun EventLine(time: String, event: String, detail: String, accent: Color = Pitch) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(color = Mint, shape = RoundedCornerShape(8.dp)) {
            Text(
                time,
                color = accent,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(event, color = Ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun toneForState(state: String): Color = when (state.lowercase()) {
    "vencida", "ausente", "no disponible", "bloqueado" -> Rose
    "pendiente", "tarde" -> Amber
    else -> Mint
}

@Composable
fun WhiteSpace(height: Int = 6) {
    Spacer(Modifier.height(height.dp))
}
