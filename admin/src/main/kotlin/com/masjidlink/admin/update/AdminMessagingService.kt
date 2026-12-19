package com.masjidlink.admin.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.masjidlink.admin.MainActivity

/**
 * Menerima push FCM (pesan data) untuk update aplikasi admin dan menampilkan notifikasi lokal.
 * Klik notifikasi membuka [MainActivity] dengan aksi [AdminUpdater.AKSI_UNDUH], yang memulai unduh dan pasang.
 *
 * Payload data yang diharapkan: type=admin_update, versionCode, versionName, catatan.
 */
class AdminMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        if (data["type"] != TIPE_UPDATE_ADMIN) return

        val kode = data["versionCode"]?.toLongOrNull() ?: return
        val terpasang = PackageInfoCompat.getLongVersionCode(
            packageManager.getPackageInfo(packageName, 0),
        )
        // Abaikan push untuk versi yang sudah terpasang atau lebih lama.
        if (kode <= terpasang) return

        tampilkanNotifikasi(
            versi = data["versionName"].orEmpty().ifBlank { kode.toString() },
            catatan = data["catatan"].orEmpty(),
        )
    }

    private fun tampilkanNotifikasi(versi: String, catatan: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val nm = NotificationManagerCompat.from(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(KANAL, "Update aplikasi", NotificationManager.IMPORTANCE_HIGH),
            )
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            action = AdminUpdater.AKSI_UNDUH
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val isi = buildString {
            append("Versi ").append(versi)
            if (catatan.isNotBlank()) append(" - ").append(catatan)
            append(". Ketuk untuk mengunduh dan memasang.")
        }
        val notif = NotificationCompat.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Update MasjidLink Admin tersedia")
            .setContentText(isi)
            .setStyle(NotificationCompat.BigTextStyle().bigText(isi))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(ID_NOTIF, notif) }
    }

    companion object {
        const val TOPIK_UPDATE_ADMIN = "admin_update"
        const val TIPE_UPDATE_ADMIN = "admin_update"
        private const val KANAL = "update_admin"
        // Sama dengan notifikasi AdminUpdater agar keduanya saling menggantikan, bukan dobel.
        private const val ID_NOTIF = 4107
    }
}
