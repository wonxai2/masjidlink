package com.masjidlink.admin

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.masjidlink.admin.ui.SetupFirebaseScreen
import com.masjidlink.admin.ui.AdminRoot
import com.masjidlink.admin.ui.TemaMasjidLink
import com.masjidlink.admin.update.AdminUpdater
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // Lazy: AdminUpdater bergantung pada Firebase, jadi hanya dibuat bila Firebase sudah siap.
    @Inject lateinit var updater: Lazy<AdminUpdater>

    private val izinNotifikasi =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* tanpa izin, update tetap muncul di app */ }

    private var firebaseSiap = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        firebaseSiap = FirebaseApp.getApps(this).isNotEmpty()
        if (firebaseSiap) {
            updater.get().mulai()
            mintaIzinNotifikasi()
            tanganiIntent(intent)
        }
        setContent {
            TemaMasjidLink {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (firebaseSiap) AdminRoot() else SetupFirebaseScreen()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (firebaseSiap) tanganiIntent(intent)
    }

    private fun tanganiIntent(intent: Intent?) {
        if (intent?.action == AdminUpdater.AKSI_UNDUH) {
            intent.action = null
            updater.get().unduhDanPasang()
        }
    }

    private fun mintaIzinNotifikasi() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            izinNotifikasi.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
