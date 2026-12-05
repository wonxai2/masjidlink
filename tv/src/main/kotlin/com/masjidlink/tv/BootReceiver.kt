package com.masjidlink.tv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Membuka aplikasi otomatis setelah TV menyala.
 *
 * Batasan per versi Android:
 * - API 26-28 (Android 8-9): activity boleh dibuka dari receiver.
 * - API 29+ (Android 10+): activity dari latar belakang diblokir kecuali aplikasi punya izin
 *   "Tampil di atas aplikasi lain" (SYSTEM_ALERT_WINDOW). Izin ini diberikan manual lewat Pengaturan TV.
 * - Sebagian merek TV (mis. dengan mode hemat daya) tetap membatasi autostart; perlu dicek di perangkat.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val aksi = intent.action
        if (aksi != Intent.ACTION_BOOT_COMPLETED && aksi != "android.intent.action.QUICKBOOT_POWERON") return
        val buka = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try {
            context.startActivity(buka)
        } catch (e: Exception) {
            Log.w("BootReceiver", "Gagal membuka aplikasi saat boot", e)
        }
    }
}
