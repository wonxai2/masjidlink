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
    /** Template layar TV: [TEMPLATE_1] (tampilan lama) atau [TEMPLATE_2]. */
    val template: String = TEMPLATE_1,
    /** Nama event yang dihitung mundur di TV (misalnya "Ramadhan"); kosong = tidak ada event. */
    val eventNama: String = "",
    /** Tanggal event format ISO yyyy-MM-dd (zona waktu masjid); kosong = tidak ada event. */
    val eventTanggal: String = "",
) {
    companion object {
        const val TEMPLATE_1 = "1"
        const val TEMPLATE_2 = "2"
        val SEMUA_TEMPLATE = listOf(TEMPLATE_1, TEMPLATE_2)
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
    /** Tautan gambar (Google Photos atau URL gambar langsung); dipakai bila [mediaId] kosong. */
    val imageUrl: String? = null,
    /** Tautan video YouTube atau TikTok; bila terisi, TV memutar video ini pada slide pengumuman. */
    val videoUrl: String? = null,
) {
    fun aktifPada(now: Instant) = !now.isBefore(startAt) && now.isBefore(endAt)
}

/** Hadist atau ayat yang ditampilkan bergiliran di TV (Template 2). */
data class Hadist(
    val id: String = "",
    /** Isi hadist/ayat, tanpa sumber. */
    val teks: String = "",
    /** Sumber, misalnya "QS. Ar-Ra'd: 28" atau "HR. Bukhari". */
    val sumber: String = "",
    val aktif: Boolean = true,
    val urutan: Int = 0,
)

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
) {
    /** Dianggap online bila lapor terakhir dalam [batasMenit] menit terakhir; belum pernah lapor = offline. */
    fun online(sekarang: Instant, batasMenit: Long = BATAS_OFFLINE_MENIT): Boolean =
        lastSeenAt != null && lastSeenAt.isAfter(sekarang.minusSeconds(batasMenit * 60))

    companion object {
        /**
         * TV melapor tiap 6 jam (lihat TvViewModel.detakPerangkat), jadi batas dibuat 7 jam (420 menit):
         * sedikit di atas interval lapor. Satu laporan yang gagal membuat TV tampak offline.
         */
        const val BATAS_OFFLINE_MENIT = 420L
    }
}

/** [Device] beserta masjid pemiliknya, diambil dari query collection group "devices" (superadmin). */
data class PerangkatMasjid(
    val masjidId: String = "",
    val device: Device = Device(),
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

/**
 * Konfigurasi update aplikasi TV (dokumen global app_config/tv_update). Hanya superadmin yang menulis;
 * TV membaca lalu mengunduh APK dari [linkDrive] bila [versionCode] lebih baru dari versi terpasang.
 */
data class UpdateTv(
    val linkDrive: String = "",
    val versionCode: Long = 0,
    val versionName: String = "",
    /** SHA-256 APK (hex, opsional) untuk memastikan berkas yang diunduh utuh dan tidak tertukar. */
    val sha256: String = "",
    val catatan: String = "",
    val updatedBy: String = "",
    val updatedAt: Instant? = null,
) {
    val aktif: Boolean get() = linkDrive.isNotBlank() && versionCode > 0

    companion object {
        const val EMAIL_SUPERADMIN = "aq.wonx@gmail.com"

        /** Mengubah tautan berbagi Google Drive menjadi tautan unduh langsung; null bila bukan tautan Drive. */
        fun tautanUnduh(link: String): String? {
            val t = link.trim()
            val id = Regex("""drive\.google\.com/file/d/([A-Za-z0-9_-]{10,})""").find(t)?.groupValues?.get(1)
                ?: Regex("""drive\.google\.com/(?:open|uc)\?(?:.*&)?id=([A-Za-z0-9_-]{10,})""").find(t)?.groupValues?.get(1)
                ?: return null
            return "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t"
        }
    }
}

/**
 * Konfigurasi update aplikasi admin (dokumen global app_config/admin_update). Hanya superadmin yang menulis;
 * aplikasi admin menampilkan notifikasi, lalu mengunduh APK dari [linkDrive] bila [versionCode] lebih baru
 * dari versi terpasang.
 */
data class UpdateAdmin(
    val linkDrive: String = "",
    val versionCode: Long = 0,
    val versionName: String = "",
    /** SHA-256 APK (hex, opsional) untuk memastikan berkas yang diunduh utuh dan tidak tertukar. */
    val sha256: String = "",
    val catatan: String = "",
    val updatedBy: String = "",
    val updatedAt: Instant? = null,
) {
    val aktif: Boolean get() = linkDrive.isNotBlank() && versionCode > 0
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
