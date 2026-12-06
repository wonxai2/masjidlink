package com.masjidlink.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.google.firebase.FirebaseApp
import com.masjidlink.tv.ui.SetupFirebaseScreen
import com.masjidlink.tv.ui.SkalaTv
import com.masjidlink.tv.ui.TvRoot
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val siap = FirebaseApp.getApps(this).isNotEmpty()
        setContent { SkalaTv { if (siap) TvRoot() else SetupFirebaseScreen() } }
    }
}
