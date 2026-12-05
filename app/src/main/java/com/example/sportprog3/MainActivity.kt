package com.example.sportprog3

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.sportprog3.data.remote.FirebaseEmulator
import com.example.sportprog3.presentation.EmulatorLocalNetworkGate
import com.example.sportprog3.presentation.navigation.PrototypeApp
import com.example.sportprog3.ui.theme.SportProG3Theme

class MainActivity : ComponentActivity() {
    // Always true outside the emulator variant, so debug/release behavior is unchanged.
    private var localNetworkGranted by mutableStateOf(true)

    private val localNetworkRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            localNetworkGranted = granted
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        localNetworkGranted = FirebaseEmulator.hasLocalNetworkPermission(this)
        if (!localNetworkGranted) localNetworkRequest.launch(FirebaseEmulator.LOCAL_NETWORK_PERMISSION)
        setContent {
            SportProG3Theme {
                // PrototypeApp (and every Firebase call) is not composed until the permission is granted.
                if (localNetworkGranted) {
                    PrototypeApp()
                } else {
                    EmulatorLocalNetworkGate(
                        onRequest = { localNetworkRequest.launch(FirebaseEmulator.LOCAL_NETWORK_PERMISSION) },
                        onOpenSettings = {
                            startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                            )
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Picks up a grant made from system settings after a "don't ask again" denial.
        localNetworkGranted = FirebaseEmulator.hasLocalNetworkPermission(this)
    }
}
