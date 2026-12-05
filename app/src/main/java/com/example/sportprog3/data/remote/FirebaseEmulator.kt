package com.example.sportprog3.data.remote

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.sportprog3.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings

/**
 * Wires the `emulator` build type to the local Firebase Emulator Suite. It is a no-op in every
 * other build type (BuildConfig.USE_FIREBASE_EMULATOR is false), so release behavior is unchanged.
 *
 * Isolation: the emulator variant ships its own fake google-services.json (project demo-sportpro),
 * and this class refuses to continue (fail closed) if the initialized project is anything else, so
 * it can never fall back to the shared Firebase project.
 */
object FirebaseEmulator {
    const val PROJECT_ID = "demo-sportpro"
    const val HOST = "10.0.2.2"
    const val AUTH_PORT = 9099
    const val FIRESTORE_PORT = 8080

    val enabled: Boolean get() = BuildConfig.USE_FIREBASE_EMULATOR

    // Android 17 (API 37) blocks traffic to local-network addresses (10.0.2.2 is the emulator's host
    // alias) for apps targeting 37+ until ACCESS_LOCAL_NETWORK is granted; blocked TCP times out.
    const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

    val requiresLocalNetworkPermission: Boolean get() = enabled && Build.VERSION.SDK_INT >= 37

    fun hasLocalNetworkPermission(context: Context): Boolean =
        !requiresLocalNetworkPermission ||
            context.checkSelfPermission(LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Must run before the first FirebaseAuth/FirebaseFirestore use (Application.onCreate). */
    fun configureIfEnabled() {
        if (!enabled) return
        val projectId = FirebaseApp.getInstance().options.projectId
        check(projectId == PROJECT_ID) {
            "Emulator build must use project $PROJECT_ID but found '$projectId'. Refusing to start."
        }
        FirebaseAuth.getInstance().useEmulator(HOST, AUTH_PORT)
        val firestore = FirebaseFirestore.getInstance()
        // Memory cache: no persisted data survives an emulator reset. Settings first, host last.
        firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
            .build()
        firestore.useEmulator(HOST, FIRESTORE_PORT)
    }
}
