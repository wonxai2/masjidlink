package com.masjidlink.tv.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.masjidlink.core.data.AuthRepository
import com.masjidlink.core.data.MasjidRepository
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

/** Update yang sudah diunduh dan diverifikasi, menunggu pengguna menekan info update untuk memasangnya. */
data class UpdateSiap(val versionCode: Long, val versionName: String, val catatan: String, val berkas: File)

/**
 * Update otomatis TV: mengamati dokumen app_config/tv_update, mengunduh APK dari Google Drive bila versionCode
 * lebih baru dari yang terpasang, memverifikasi (SHA-256 bila diisi, nama paket, versionCode), lalu memasang
 * lewat PackageInstaller. Android hanya mengizinkan pemasangan tanpa layar konfirmasi bila aplikasi adalah
 * device owner atau pembaruan dari installer yang sama; selain itu muncul satu layar "Pasang" di TV.
 */
@Singleton
class TvUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: AuthRepository,
    private val repo: MasjidRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var berjalan = false

    private val _siap = MutableStateFlow<UpdateSiap?>(null)

    /** Non-null bila APK update sudah selesai diunduh dan lolos verifikasi, tetapi belum dipasang. */
    val siap: StateFlow<UpdateSiap?> = _siap.asStateFlow()

    private companion object {
        const val AKSI_STATUS = "com.masjidlink.tv.update.STATUS"
        const val JEDA_GAGAL_MS = 5L * 60_000
        const val MAKS_GAGAL = 5
        const val MAKS_BYTES = 300L * 1024 * 1024
    }

    @Synchronized
    fun mulai() {
        if (berjalan) return
        berjalan = true
        scope.launch {
            while (isActive) {
                try {
                    auth.masukAnonim()
                    repo.amatiUpdateTv().collectLatest { u -> tangani(u) }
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

    private suspend fun tangani(u: UpdateTv) {
        if (!(u.aktif && u.versionCode > versiTerpasang())) { _siap.value = null; return }
        // Versi ini sudah diunduh dan menunggu diklik; jangan unduh ulang.
        if (_siap.value?.versionCode == u.versionCode) return
        _siap.value = null
        var gagal = 0
        while (u.aktif && u.versionCode > versiTerpasang() && gagal < MAKS_GAGAL) {
            val ok = try {
                withContext(Dispatchers.IO) { unduhDanSiapkan(u) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            if (ok) return
            gagal++
            delay(JEDA_GAGAL_MS)
        }
    }

    private fun unduhDanSiapkan(u: UpdateTv): Boolean {
        val url = UpdateTv.tautanUnduh(u.linkDrive) ?: return false
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        val apk = File(dir, "tv-update-${u.versionCode}.apk")
        dir.listFiles()?.filter { it != apk }?.forEach { it.delete() }

        val hash = unduh(url, apk) ?: return false
        if (u.sha256.isNotBlank() && !hash.equals(u.sha256, ignoreCase = true)) { apk.delete(); return false }

        // Pastikan berkas benar-benar APK aplikasi ini dengan versi yang dijanjikan.
        val info = context.packageManager.getPackageArchiveInfo(apk.path, 0)
        if (info == null || info.packageName != context.packageName ||
            PackageInfoCompat.getLongVersionCode(info) != u.versionCode ||
            PackageInfoCompat.getLongVersionCode(info) <= versiTerpasang()
        ) { apk.delete(); return false }

        // Tidak langsung memasang: tandai siap, lalu UI menampilkan info update yang bisa diklik.
        _siap.value = UpdateSiap(u.versionCode, u.versionName, u.catatan, apk)
        return true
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

    /** Dipanggil saat info update diklik: memasang APK yang sudah diunduh lewat PackageInstaller. */
    fun pasangUpdate() {
        val siap = _siap.value ?: return
        scope.launch {
            try {
                if (siap.berkas.isFile) pasang(siap.berkas) else _siap.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Gagal memulai pemasangan; info update tetap tampil sehingga bisa diklik lagi.
            }
        }
    }

    private fun pasang(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { sesi ->
            apk.inputStream().use { masuk ->
                sesi.openWrite("tv-update.apk", 0, apk.length()).use { keluar ->
                    masuk.copyTo(keluar)
                    sesi.fsync(keluar)
                }
            }
            val intent = Intent(context, HasilPasangReceiver::class.java).setAction(AKSI_STATUS)
            val pi = PendingIntent.getBroadcast(
                context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            sesi.commit(pi.intentSender)
        }
    }
}

/** Menerima hasil PackageInstaller; bila Android meminta konfirmasi, tampilkan layar konfirmasinya di TV. */
class HasilPasangReceiver : BroadcastReceiver() {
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
