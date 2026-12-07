package com.masjidlink.admin

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.google.firebase.FirebaseApp
import com.masjidlink.admin.ui.SetupFirebaseScreen
import com.masjidlink.admin.ui.AdminRoot
import com.masjidlink.admin.ui.TemaMasjidLink
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val siap = FirebaseApp.getApps(this).isNotEmpty()
        setContent {
            TemaMasjidLink {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (siap) AdminRoot() else SetupFirebaseScreen()
                }
            }
        }
    }
}
