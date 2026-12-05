package com.masjidlink.core.model

import java.time.Instant
import java.time.ZoneId

/** Zona waktu Indonesia. */
enum class ZonaWaktu(val label: String, val zoneId: String) {
    WIB("WIB", "Asia/Jakarta"),
    WITA("WITA", "Asia/Makassar"),
    WIT("WIT", "Asia/Jayapura");

    val zone: ZoneId get() = ZoneId.of(zoneId)

    companion object {
        fun dari(zoneId: String): ZonaWaktu = entries.firstOrNull { it.zoneId == zoneId } ?: WIB
    }
}

enum class WaktuSholat(val label: String) {
    SUBUH("Subuh"),
    DZUHUR("Dzuhur"),
    ASHAR("Ashar"),
    MAGHRIB("Maghrib"),
    ISYA("Isya")
}

/** Satu nilai menit untuk setiap waktu sholat. */
data class MenitPerWaktu(
    val subuh: Int = 0,
    val dzuhur: Int = 0,
    val ashar: Int = 0,
    val maghrib: Int = 0,
    val isya: Int = 0,
) {
    operator fun get(w: WaktuSholat): Int = when (w) {
        WaktuSholat.SUBUH -> subuh
        WaktuSholat.DZUHUR -> dzuhur
        WaktuSholat.ASHAR -> ashar
        WaktuSholat.MAGHRIB -> maghrib
        WaktuSholat.ISYA -> isya
    }

    fun with(w: WaktuSholat, menit: Int): MenitPerWaktu = when (w) {
        WaktuSholat.SUBUH -> copy(subuh = menit)
        WaktuSholat.DZUHUR -> copy(dzuhur = menit)
        WaktuSholat.ASHAR -> copy(ashar = menit)
        WaktuSholat.MAGHRIB -> copy(maghrib = menit)
        WaktuSholat.ISYA -> copy(isya = menit)
    }
}

data class Masjid(
    val id: String = "",
    val name: String = "",
    val address: String = "",
    val city: String = "",
    val lat: Double = -6.2,
    val lng: Double = 106.8166,
    val timezone: String = ZonaWaktu.WIB.zoneId,
    val adminUids: List<String> = emptyList(),
    val deviceUids: List<String> = emptyList(),
)

data class DisplayConfig(
    val koreksiMenit: MenitPerWaktu = MenitPerWaktu(),
    val jedaIqomahMenit: MenitPerWaktu = MenitPerWaktu(10, 10, 10, 7, 10),
    val durasiSholatMenit: Int = 10,
    /** Berapa menit sebelum waktu sholat layar TV menampilkan "Menjelang adzan"; 0 = nonaktif. */
    val menjelangAdzanMenit: Int = 10,
    val runningText: String = "",
    val tema: String = TEMA_HIJAU,
    val updatedAt: Instant? = null,
    /** Pesan di layar TV selama sholat berlangsung, di bawah judul nama sholat. */
    val pesanSholat: String = PESAN_SHOLAT_BAWAAN,
    /** ID media yang dipakai sebagai latar bawaan TV; kosong = gambar bawaan aplikasi. */
    val latarMediaId: String = "",
) {
    companion object {
        const val PESAN_SHOLAT_BAWAAN =
            "Harap Jamaah mematikan handphone agar tidak mengganggu ke-khusyu-an sholat"
        const val TEMA_HIJAU = "hijau"
        const val TEMA_BIRU = "biru"
        const val TEMA_GELAP = "gelap"
        val SEMUA_TEMA = listOf(TEMA_HIJAU, TEMA_BIRU, TEMA_GELAP)
    }
}

data class Announcement(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val startAt: Instant = Instant.EPOCH,
    val endAt: Instant = Instant.EPOCH,
    val priority: Int = 0,
    val mediaId: String? = null,
) {
    fun aktifPada(now: Instant) = !now.isBefore(startAt) && now.isBefore(endAt)
}

enum class TipeMedia { IMAGE, VIDEO }

data class MediaItem(
    val id: String = "",
    val fileName: String = "",
    val type: TipeMedia = TipeMedia.IMAGE,
    val sizeBytes: Long = 0,
    val sha256: String = "",
    val durationSec: Int = 10,
    val startAt: Instant = Instant.EPOCH,
    val endAt: Instant = Instant.EPOCH,
    val order: Int = 0,
) {
    fun aktifPada(now: Instant) = !now.isBefore(startAt) && now.isBefore(endAt)
}

data class Device(
    val uid: String = "",
    val name: String = "",
    val lastSeenAt: Instant? = null,
    val freeBytes: Long = 0,
    val appVersion: String = "",
)

/** Alamat penerima file di TV (jaringan lokal), diumumkan TV ke Firestore agar admin bisa mengirim tanpa pindai QR. */
data class Penerima(
    val uid: String = "",
    val host: String = "",
    val port: Int = 0,
    val token: String = "",
    val updatedAt: Instant? = null,
) {
    /** Dianggap online bila TV memperbarui alamatnya dalam [BATAS_SEGAR_MENIT] menit terakhir. */
    fun segar(sekarang: Instant) =
        port in 1..65535 && host.isNotBlank() && token.isNotBlank() &&
            updatedAt != null && updatedAt.isAfter(sekarang.minusSeconds(BATAS_SEGAR_MENIT * 60))

    companion object { const val BATAS_SEGAR_MENIT = 12L }
}

/** Pengurus masjid yang bisa dibaca manusia (email dan nama), bukan UID mentah. */
data class Pengurus(
    val uid: String = "",
    val email: String = "",
    val nama: String = "",
    val joinedAt: Instant? = null,
)

/** Undangan menjadi pengurus; ID dokumen = masjidId + "_" + email huruf kecil. */
data class Undangan(
    val masjidId: String = "",
    val masjidName: String = "",
    val email: String = "",
    val invitedBy: String = "",
    val createdAt: Instant? = null,
) {
    val id: String get() = "${masjidId}_$email"
}

data class Message(
    val id: String = "",
    val fromMasjidId: String = "",
    val toMasjidId: String = "",
    val body: String = "",
    val link: String? = null,
    val createdAt: Instant? = null,
) {
    val participants: List<String> get() = listOf(fromMasjidId, toMasjidId)
}
