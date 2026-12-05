package com.example.sportprog3

import android.app.Application
import com.example.sportprog3.data.remote.FirebaseEmulator
import com.example.sportprog3.data.remote.FirebaseMatchManager

class SportProApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseEmulator.enabled) {
            FirebaseEmulator.configureIfEnabled()
        } else {
            FirebaseMatchManager.enableOfflinePersistence()
        }
    }
}
