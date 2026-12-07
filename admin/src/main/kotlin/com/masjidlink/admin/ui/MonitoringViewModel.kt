package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.masjidlink.core.data.AuthRepository
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.Masjid
import com.masjidlink.core.model.PerangkatMasjid
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.Instant
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Monitoring semua masjid dan TV-nya; hanya untuk superadmin (penjaga sebenarnya: firestore.rules). */
@HiltViewModel
class MonitoringViewModel @Inject constructor(
    private val repo: MasjidRepository,
    private val auth: AuthRepository,
) : ViewModel() {

    data class UiState(
        val memuat: Boolean = true,
        val superadmin: Boolean = false,
        val hasil: MonitoringLogic.Hasil = MonitoringLogic.Hasil(),
        val galat: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    /** Menghitung ulang status online tiap menit walau data Firestore tidak berubah. */
    private val denyut = flow {
        while (true) {
            emit(Instant.now())
            delay(60_000L)
        }
    }

    init {
        val p = auth.penggunaSaatIni()
        val superadmin = UpdateTvLogic.superadmin(p?.email, p?.emailTerverifikasi == true)
        if (!superadmin) {
            // Tidak memasang listener sama sekali bila bukan superadmin.
            _ui.update { it.copy(memuat = false, superadmin = false) }
        } else {
            _ui.update { it.copy(superadmin = true) }
            viewModelScope.launch {
                combine(repo.amatiSemuaMasjid(), repo.amatiSemuaPerangkat(), denyut) { masjid, perangkat, sekarang ->
                    MonitoringLogic.susun(masjid, perangkat, sekarang)
                }
                    // Galat jaringan/server: tampilkan pesan lalu pasang ulang listener tiap 15 detik.
                    // Pesan hilang otomatis begitu data berhasil dimuat (collect mengosongkan galat).
                    // Izin ditolak tidak diulang karena hasilnya akan sama.
                    .retryWhen { e, _ ->
                        _ui.update { it.copy(memuat = false, galat = galatMonitoring(e)) }
                        val ditolak = e is FirebaseFirestoreException &&
                            e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                        if (ditolak) false else { delay(15_000L); true }
                    }
                    .catch { /* galat sudah ditampilkan oleh retryWhen */ }
                    .collect { h -> _ui.update { it.copy(memuat = false, hasil = h, galat = null) } }
            }
        }
    }

    private fun galatMonitoring(e: Throwable): String =
        if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            "Server menolak akses monitoring. Pastikan masuk dengan akun superadmin yang emailnya sudah terverifikasi, dan aturan Firestore terbaru sudah di-deploy."
        } else {
            PesanGalat.dari(e, "Gagal memuat data monitoring.")
        }

    fun hapusPesan() = _ui.update { it.copy(galat = null) }
}

/** Perhitungan dan format untuk layar monitoring (tanpa ketergantungan Android/Firebase agar mudah diuji). */
object MonitoringLogic {

    data class Ringkasan(val totalMasjid: Int = 0, val totalTv: Int = 0, val online: Int = 0) {
        val offline: Int get() = totalTv - online
    }

    data class BarisMasjid(
        val masjid: Masjid,
        val terdaftar: Int,
        val online: Int,
        val versi: String,
        /** Sisa penyimpanan terkecil di antara TV yang pernah lapor; null bila belum ada laporan. */
        val sisaBytes: Long?,
        val terakhirTerlihat: Instant?,
    )

    data class Hasil(
        val ringkasan: Ringkasan = Ringkasan(),
        val baris: List<BarisMasjid> = emptyList(),
        val masjidTerpotong: Boolean = false,
        val perangkatTerpotong: Boolean = false,
        /** Waktu perhitungan; berubah tiap menit sehingga teks "terakhir terlihat" ikut segar. */
        val sekarang: Instant = Instant.EPOCH,
    )

    /**
     * Total TV = jumlah deviceUids semua masjid (TV yang belum pernah lapor tetap dihitung, sebagai offline).
     * Dokumen devices yang UID-nya tidak lagi ada di deviceUids diabaikan.
     */
    fun susun(masjid: List<Masjid>, perangkat: List<PerangkatMasjid>, sekarang: Instant): Hasil {
        val perMasjid = perangkat.groupBy { it.masjidId }
        val baris = masjid.map { m ->
            val tv = perMasjid[m.id].orEmpty().map { it.device }.filter { it.uid in m.deviceUids }
            BarisMasjid(
                masjid = m,
                terdaftar = m.deviceUids.size,
                online = tv.count { it.online(sekarang) },
                versi = tv.map { it.appVersion }.filter { it.isNotBlank() }.distinct().sorted().joinToString(", ").ifEmpty { "-" },
                sisaBytes = tv.minOfOrNull { it.freeBytes },
                terakhirTerlihat = tv.mapNotNull { it.lastSeenAt }.maxOrNull(),
            )
        }
        return Hasil(
            ringkasan = Ringkasan(
                totalMasjid = baris.size,
                totalTv = baris.sumOf { it.terdaftar },
                online = baris.sumOf { it.online },
            ),
            baris = baris,
            masjidTerpotong = masjid.size >= MasjidRepository.BATAS_MASJID_MONITORING,
            perangkatTerpotong = perangkat.size >= MasjidRepository.BATAS_PERANGKAT_MONITORING,
            sekarang = sekarang,
        )
    }

    fun formatUkuran(bytes: Long?): String = when {
        bytes == null || bytes < 0 -> "-"
        bytes >= 1L shl 30 -> String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024 * 1024))
        else -> String.format(Locale.US, "%d MB", bytes / (1024 * 1024))
    }

    fun formatTerakhir(t: Instant?, sekarang: Instant): String {
        if (t == null) return "Belum pernah lapor"
        val menit = Duration.between(t, sekarang).toMinutes().coerceAtLeast(0)
        return when {
            menit < 1 -> "Baru saja"
            menit < 60 -> "$menit menit lalu"
            menit < 24 * 60 -> "${menit / 60} jam lalu"
            else -> "${menit / (24 * 60)} hari lalu"
        }
    }
}
