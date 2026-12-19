package com.masjidlink.admin.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.masjidlink.admin.MainActivity
import com.masjidlink.core.data.AuthRepository
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.UpdateAdmin
import com.masjidlink.core.model.UpdateTv
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Status proses update aplikasi admin yang dapat diamati UI. */
sealed interface StatusUpdateAdmin {
    data object Tidak : StatusUpdateAdmin
    data class Tersedia(val update: UpdateAdmin) : StatusUpdateAdmin
    data class Mengunduh(val update: UpdateAdmin) : StatusUpdateAdmin
    data class Memasang(val update: UpdateAdmin) : StatusUpdateAdmin
    data class Gagal(val update: UpdateAdmin, val pesan: String) : StatusUpdateAdmin
}

/**
 * Update otomatis aplikasi admin: mengamati app_config/admin_update, menampilkan notifikasi bila ada versionCode
 * lebih baru dari yang terpasang. Saat notifikasi diklik, APK diunduh dari Google Drive, diverifikasi (SHA-256 bila
 * diisi, nama paket, versionCode), lalu dipasang lewat PackageInstaller. Android tetap menampilkan layar
 * konfirmasi "Pasang" dan, bila perlu, meminta izin "pasang aplikasi dari sumber ini".
 */
@Singleton
class AdminUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: AuthRepository,
    private val repo: MasjidRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var berjalan = false
    private var sedangProses = false

    private val _status = MutableStateFlow<StatusUpdateAdmin>(StatusUpdateAdmin.Tidak)
    val status: StateFlow<StatusUpdateAdmin> = _status.asStateFlow()

    companion object {
        const val AKSI_UNDUH = "com.masjidlink.admin.update.UNDUH"
        const val AKSI_STATUS = "com.masjidlink.admin.update.STATUS"
        private const val KANAL = "update_admin"
        private const val ID_NOTIF = 4107
        private const val MAKS_BYTES = 300L * 1024 * 1024
    }

    @Synchronized
    fun mulai() {
        if (berjalan) return
        berjalan = true
        scope.launch {
            while (isActive) {
                try {
                    if (auth.penggunaSaatIni() == null) { delay(5_000L); continue }
                    // Berlangganan topic FCM agar push update diterima walau aplikasi tidak sedang dibuka.
                    runCatching {
                        FirebaseMessaging.getInstance().subscribeToTopic(AdminMessagingService.TOPIK_UPDATE_ADMIN)
                    }
                    repo.amatiUpdateAdmin().collectLatest { u -> tangani(u) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    delay(60_000L)
                }
            }
        }
    }

    private fun versiTerpasang(): Long =
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    private fun tangani(u: UpdateAdmin) {
        if (!(u.aktif && u.versionCode > versiTerpasang())) {
            _status.value = StatusUpdateAdmin.Tidak
            NotificationManagerCompat.from(context).cancel(ID_NOTIF)
            return
        }
        if (sedangProses) return
        val sudahTersedia = (_status.value as? StatusUpdateAdmin.Tersedia)?.update?.versionCode == u.versionCode
        _status.value = StatusUpdateAdmin.Tersedia(u)
        if (!sudahTersedia) tampilkanNotifikasi(u)
    }

    private fun tampilkanNotifikasi(u: UpdateAdmin) {
        val nm = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(KANAL, "Update aplikasi", NotificationManager.IMPORTANCE_HIGH),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        val intent = Intent(context, MainActivity::class.java).apply {
            action = AKSI_UNDUH
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val judul = "Update MasjidLink Admin tersedia"
        val isi = buildString {
            append("Versi ").append(u.versionName.ifBlank { u.versionCode.toString() })
            if (u.catatan.isNotBlank()) append(" - ").append(u.catatan)
            append(". Ketuk untuk mengunduh dan memasang.")
        }
        val notif = NotificationCompat.Builder(context, KANAL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(judul)
            .setContentText(isi)
            .setStyle(NotificationCompat.BigTextStyle().bigText(isi))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(ID_NOTIF, notif) }
    }

    /** Dipanggil saat notifikasi atau tombol update diklik: unduh, verifikasi, lalu pasang. */
    fun unduhDanPasang() {
        val u = when (val s = _status.value) {
            is StatusUpdateAdmin.Tersedia -> s.update
            is StatusUpdateAdmin.Gagal -> s.update
            else -> return
        }
        if (sedangProses) return
        sedangProses = true
        NotificationManagerCompat.from(context).cancel(ID_NOTIF)
        scope.launch {
            try {
                _status.value = StatusUpdateAdmin.Mengunduh(u)
                val apk = withContext(Dispatchers.IO) { unduhDanSiapkan(u) }
                if (apk == null) {
                    _status.value = StatusUpdateAdmin.Gagal(
                        u, "Unduhan gagal. Pastikan link Drive dibagikan ke 'Siapa saja yang memiliki link' dan koneksi internet aktif.",
                    )
                } else {
                    _status.value = StatusUpdateAdmin.Memasang(u)
                    pasang(apk)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.value = StatusUpdateAdmin.Gagal(u, "Pemasangan gagal: ${e.message ?: "tidak diketahui"}")
            } finally {
                sedangProses = false
            }
        }
    }

    private fun unduhDanSiapkan(u: UpdateAdmin): File? {
        val url = UpdateTv.tautanUnduh(u.linkDrive) ?: return null
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        val apk = File(dir, "admin-update-${u.versionCode}.apk")
        dir.listFiles()?.filter { it != apk }?.forEach { it.delete() }

        val hash = unduh(url, apk) ?: return null
        if (u.sha256.isNotBlank() && !hash.equals(u.sha256, ignoreCase = true)) { apk.delete(); return null }

        // Pastikan berkas benar-benar APK aplikasi ini dengan versi yang dijanjikan.
        val info = context.packageManager.getPackageArchiveInfo(apk.path, 0)
        if (info == null || info.packageName != context.packageName ||
            PackageInfoCompat.getLongVersionCode(info) != u.versionCode ||
            PackageInfoCompat.getLongVersionCode(info) <= versiTerpasang()
        ) { apk.delete(); return null }
        return apk
    }

    /** Mengunduh ke [tujuan] dan mengembalikan SHA-256 (hex); null bila gagal atau bukan berkas biner. */
    private fun unduh(alamat: String, tujuan: File): String? {
        val koneksi = (URL(alamat).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000; readTimeout = 30_000; instanceFollowRedirects = true
        }
        try {
            if (koneksi.responseCode != 200) return null
            // Drive membalas HTML bila link tidak dibagikan publik atau terkena batas kuota.
            if (koneksi.contentType.orEmpty().startsWith("text/html", ignoreCase = true)) return null
            val md = MessageDigest.getInstance("SHA-256")
            var total = 0L
            koneksi.inputStream.use { masuk ->
                tujuan.outputStream().use { keluar ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = masuk.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAKS_BYTES) { tujuan.delete(); return null }
                        md.update(buf, 0, n)
                        keluar.write(buf, 0, n)
                    }
                }
            }
            if (total == 0L) { tujuan.delete(); return null }
            return md.digest().joinToString("") { "%02x".format(it) }
        } finally {
            koneksi.disconnect()
        }
    }

    private fun pasang(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { sesi ->
            apk.inputStream().use { masuk ->
                sesi.openWrite("admin-update.apk", 0, apk.length()).use { keluar ->
                    masuk.copyTo(keluar)
                    sesi.fsync(keluar)
                }
            }
            val intent = Intent(context, HasilPasangAdminReceiver::class.java)
                .setAction(AKSI_STATUS).setPackage(context.packageName)
            val pi = PendingIntent.getBroadcast(
                context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            sesi.commit(pi.intentSender)
        }
    }
}

/** Menerima hasil PackageInstaller; bila Android meminta konfirmasi, tampilkan layar konfirmasinya. */
class HasilPasangAdminReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val konfirmasi = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            konfirmasi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(konfirmasi) }
        }
    }
}
