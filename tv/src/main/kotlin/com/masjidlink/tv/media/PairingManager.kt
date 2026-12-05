package com.masjidlink.tv.media

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.Masjid
import com.masjidlink.core.transfer.Pairing
import com.masjidlink.core.transfer.PairingPayload
import com.masjidlink.core.transfer.PairingTokenStore
import com.masjidlink.core.transfer.Protocol
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mengelola pairing TV: menampilkan QR berisi deviceUid, nama layanan LAN, dan token sekali pakai
 * yang kedaluwarsa. Token diverifikasi oleh aplikasi pengurus sebelum mengirim file.
 */
@Singleton
class PairingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: MasjidRepository,
    private val tokenStore: PairingTokenStore,
) {
    private var nsd: NsdManager? = null
    private var nsdJob: Job? = null
    private var serverPort = 0

    /** Memulai pengumuman layanan pairing di jaringan lokal melalui NSD. */
    fun mulaiPairing(port: Int, deviceUid: String) {
        serverPort = port
        nsdJob?.cancel()
        nsdJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                withContext(Dispatchers.Main) {
                    nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
                }
                val info = NsdServiceInfo().apply {
                    serviceName = Pairing.namaLayanan(deviceUid)
                    serviceType = Pairing.TIPE_LAYANAN
                    this@apply.port = port
                }
                withContext(Dispatchers.Main) {
                    nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, nsdCallback)
                }
            } catch (e: Exception) {
                // NSD tidak tersedia di semua TV; pairing tetap bisa lewat QR manual.
            }
        }
    }

    /** Menghentikan pengumuman layanan pairing. */
    fun hentikanPairing() {
        nsdJob?.cancel()
        nsdJob = null
        CoroutineScope(Dispatchers.Main).launch {
            nsd?.unregisterService(nsdCallback)
        }
    }

    private val nsdCallback = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(NsdServiceInfo: NsdServiceInfo) {}
        override fun onRegistrationFailed(NsdServiceInfo: NsdServiceInfo, errorCode: Int) {}
        override fun onServiceUnregistered(NsdServiceInfo: NsdServiceInfo) {}
        override fun onUnregistrationFailed(NsdServiceInfo: NsdServiceInfo, errorCode: Int) {}
    }

    /** Menghasilkan payload QR pairing yang bisa dipindai aplikasi pengurus. */
    fun buatPayload(deviceUid: String): PairingPayload {
        return tokenStore.terbitkan(Instant.now(), deviceUid)
    }

    /** Memverifikasi token pairing yang dikirim aplikasi pengurus. Hanya sekali pakai dan belum kedaluwarsa. */
    fun verifikasiToken(token: String): Boolean {
        return tokenStore.pakai(token, Instant.now())
    }

    /** Mendaftarkan deviceUid ke masjid di Firestore setelah pairing berhasil. */
    fun daftarkanPerangkat(masjid: Masjid, deviceUid: String, onSukses: () -> Unit, onGagal: (Exception) -> Unit) {
        repo.tambahPerangkat(masjid.id, deviceUid, onGagal)
        onSukses()
    }

    /** Direktori media milik aplikasi (tidak perlu izin penyimpanan eksternal). */
    fun direktoriMedia(): File = context.getExternalFilesDir(null)?.let { File(it, "media") }
        ?: File(context.filesDir, "media")
}

/** Callback hasil verifikasi token dari sisi pengirim. */
data class HasilVerifikasi(val sah: Boolean, val pesan: String)

/** State yang diekspos ke layar pairing. */
data class PairingState(
    val payload: PairingPayload? = null,
    val terdaftar: Boolean = false,
    val galat: String? = null,
)
