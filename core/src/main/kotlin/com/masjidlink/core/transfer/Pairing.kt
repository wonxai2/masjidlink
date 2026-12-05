package com.masjidlink.core.transfer

import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/** Isi QR pairing yang ditampilkan TV dan dipindai aplikasi pengurus. */
@Serializable
data class PairingPayload(
    val v: Int = 1,
    val deviceUid: String,
    /** Nama layanan NSD (tipe [Pairing.TIPE_LAYANAN]) yang diumumkan TV di jaringan lokal. */
    val service: String,
    /** Token sekali pakai; tidak pernah disimpan di Firestore. */
    val token: String,
    /** Waktu kedaluwarsa, epoch milidetik. */
    val expiresAt: Long,
) {
    fun kedaluwarsa(now: Instant) = !now.isBefore(Instant.ofEpochMilli(expiresAt))
    fun keJson(): String = Protocol.json.encodeToString(this)

    companion object {
        /** Mengembalikan null bila QR bukan milik MasjidLink atau rusak. */
        fun dariJson(teks: String): PairingPayload? = runCatching {
            Protocol.json.decodeFromString<PairingPayload>(teks)
        }.getOrNull()?.takeIf {
            it.v == 1 && it.deviceUid.isNotBlank() && it.service.isNotBlank() && it.token.isNotBlank()
        }
    }
}

object Pairing {
    const val TIPE_LAYANAN = "_masjidlink._tcp"
    val MASA_BERLAKU: Duration = Duration.ofMinutes(10)

    /** Nama layanan unik per perangkat, aman untuk NSD. */
    fun namaLayanan(deviceUid: String) =
        "masjidlink-" + deviceUid.filter { it.isLetterOrDigit() }.take(8).lowercase()
}

/**
 * Menerbitkan dan memeriksa token pairing: kedaluwarsa dan hanya sekali pakai.
 * Hanya satu token aktif; menerbitkan token baru membatalkan yang lama.
 * Tidak thread-safe secara internal, jadi akses dibungkus synchronized.
 */
class PairingTokenStore constructor(private val masaBerlaku: Duration) {
    private var token: String? = null
    private var kedaluwarsa: Instant = Instant.EPOCH

    @Synchronized
    fun terbitkan(now: Instant, deviceUid: String): PairingPayload {
        val baru = Protocol.tokenBaru()
        token = baru
        kedaluwarsa = now.plus(masaBerlaku)
        return PairingPayload(
            deviceUid = deviceUid,
            service = Pairing.namaLayanan(deviceUid),
            token = baru,
            expiresAt = kedaluwarsa.toEpochMilli(),
        )
    }

    /** Benar hanya sekali untuk token yang cocok dan belum kedaluwarsa. */
    @Synchronized
    fun pakai(kandidat: String, now: Instant): Boolean {
        val aktif = token ?: return false
        if (!now.isBefore(kedaluwarsa)) {
            token = null
            return false
        }
        val cocok = MessageDigest.isEqual(aktif.toByteArray(), kandidat.toByteArray())
        if (cocok) token = null
        return cocok
    }

    @Synchronized
    fun adaTokenAktif(now: Instant): Boolean = token != null && now.isBefore(kedaluwarsa)

    @Synchronized
    fun batalkan() { token = null }
}
