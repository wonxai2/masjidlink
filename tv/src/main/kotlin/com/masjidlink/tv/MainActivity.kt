package com.masjidlink.tv

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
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
        mintaIzinTampilDiAtas()
        val siap = FirebaseApp.getApps(this).isNotEmpty()
        setContent { SkalaTv { if (siap) TvRoot() else SetupFirebaseScreen() } }
    }

    /**
     * Agar aplikasi bisa terbuka otomatis saat TV menyala (Android 10+), aplikasi perlu izin
     * "Tampil di atas aplikasi lain". Diminta sekali saja; jika layar pengaturannya tidak ada di TV,
     * pengguna perlu mengaktifkannya manual lewat Pengaturan > Aplikasi.
     */
    private fun mintaIzinTampilDiAtas() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        if (Settings.canDrawOverlays(this)) return
        val prefs = getSharedPreferences("masjidlink_tv", MODE_PRIVATE)
        if (prefs.getBoolean("sudah_minta_izin_overlay", false)) return
        prefs.edit().putBoolean("sudah_minta_izin_overlay", true).apply()
        try {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            Log.w("MainActivity", "Layar izin overlay tidak tersedia di perangkat ini", e)
        }
    }
}
