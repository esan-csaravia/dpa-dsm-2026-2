package com.example.sportprog3.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Shown by the emulator variant on Android 17+ until ACCESS_LOCAL_NETWORK is granted. */
@Composable
fun EmulatorLocalNetworkGate(onRequest: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Emulador local de Firebase")
        Text("Android 17 bloquea el acceso a la red local (10.0.2.2) hasta conceder el permiso. No se realizan operaciones de Firebase hasta entonces.")
        Button(onClick = onRequest) { Text("Conceder permiso de red local") }
        OutlinedButton(onClick = onOpenSettings) { Text("Abrir ajustes de la app") }
    }
}
