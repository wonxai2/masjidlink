package com.masjidlink.admin

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.google.firebase.FirebaseApp
import com.masjidlink.admin.ui.SetupFirebaseScreen
import com.masjidlink.admin.ui.AdminRoot
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val siap = FirebaseApp.getApps(this).isNotEmpty()
        setContent { if (siap) AdminRoot() else SetupFirebaseScreen() }
    }
}
