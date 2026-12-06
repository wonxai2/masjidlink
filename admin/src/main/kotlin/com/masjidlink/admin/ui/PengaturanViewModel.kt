package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.DisplayConfig
import com.masjidlink.core.model.Masjid
import com.masjidlink.core.model.MenitPerWaktu
import com.masjidlink.core.model.WaktuSholat
import com.masjidlink.core.model.ZonaWaktu
import com.masjidlink.core.prayer.PrayerCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class PengaturanViewModel @Inject constructor(
    private val masjidRepo: MasjidRepository,
) : ViewModel() {

    data class UiState(
        val memuat: Boolean = true,
        val masjidId: String = "",
        /** Config tersimpan di server (atau bawaan bila belum pernah disimpan). */
        val tersimpan: DisplayConfig = DisplayConfig(),
        val galat: String? = null,
        val info: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private var dimuatUntuk: String? = null

    fun muat(masjidId: String) {
        if (masjidId.isBlank() || dimuatUntuk == masjidId) return
        dimuatUntuk = masjidId
        _ui.update { it.copy(masjidId = masjidId) }
        viewModelScope.launch {
            masjidRepo.amatiConfig(masjidId)
                .catch { e -> _ui.update { it.copy(memuat = false, galat = PesanGalat.dari(e, "Gagal memuat pengaturan.")) } }
                .collect { c -> _ui.update { it.copy(memuat = false, tersimpan = c) } }
        }
    }

    fun simpan(c: DisplayConfig) {
        PengaturanLogic.periksa(c)?.let { salah -> _ui.update { it.copy(galat = salah, info = null) }; return }
        _ui.update { it.copy(galat = null, info = "Pengaturan disimpan. TV akan memperbaruinya otomatis.") }
        masjidRepo.simpanConfig(_ui.value.masjidId, c) { e ->
            _ui.update { it.copy(info = null, galat = PesanGalat.dari(e, "Pengaturan tidak dapat disimpan.")) }
        }
    }

    fun hapusPesan() = _ui.update { it.copy(galat = null, info = null) }
}

/** Logika murni pengaturan: validasi (sama dengan Security Rules) dan pratinjau jadwal. */
object PengaturanLogic {
    const val KOREKSI_MAKS = 30
    const val IQOMAH_MAKS = 60
    const val DURASI_MAKS = 60
    const val MENJELANG_MAKS = 60
    const val RUNNING_TEXT_MAKS = 500
    const val PESAN_SHOLAT_MAKS = 200
    const val EVENT_NAMA_MAKS = 60

    private val FORMAT_JAM = DateTimeFormatter.ofPattern("HH:mm")

    /** Pesan galat Indonesia bila pengaturan tidak layak, atau null bila boleh disimpan. */
    fun periksa(c: DisplayConfig): String? {
        WaktuSholat.entries.forEach { w ->
            if (c.koreksiMenit[w] !in -KOREKSI_MAKS..KOREKSI_MAKS)
                return "Koreksi ${w.label} harus antara -$KOREKSI_MAKS dan $KOREKSI_MAKS menit."
            if (c.jedaIqomahMenit[w] !in 0..IQOMAH_MAKS)
                return "Jeda iqomah ${w.label} harus antara 0 dan $IQOMAH_MAKS menit."
        }
        return when {
            c.durasiSholatMenit !in 1..DURASI_MAKS -> "Durasi sholat harus antara 1 dan $DURASI_MAKS menit."
            c.menjelangAdzanMenit !in 0..MENJELANG_MAKS ->
                "Waktu menjelang adzan harus antara 0 dan $MENJELANG_MAKS menit."
            c.runningText.length > RUNNING_TEXT_MAKS ->
                "Teks berjalan terlalu panjang (${c.runningText.length} dari $RUNNING_TEXT_MAKS huruf)."
            c.pesanSholat.length > PESAN_SHOLAT_MAKS ->
                "Pesan saat sholat terlalu panjang (${c.pesanSholat.length} dari $PESAN_SHOLAT_MAKS huruf)."
            c.tema !in DisplayConfig.SEMUA_TEMA -> "Tema tidak dikenal."
            c.template !in DisplayConfig.SEMUA_TEMPLATE -> "Template tidak dikenal."
            c.eventNama.length > EVENT_NAMA_MAKS ->
                "Nama event terlalu panjang (${c.eventNama.length} dari $EVENT_NAMA_MAKS huruf)."
            c.eventTanggal.isNotBlank() && runCatching { LocalDate.parse(c.eventTanggal.trim()) }.isFailure ->
                "Tanggal event harus berformat tahun-bulan-hari, misalnya 2027-02-08."
            else -> null
        }
    }

    /** Mengubah isian menit (boleh berkoma/kosong) menjadi angka; null bila bukan bilangan bulat. */
    fun menit(teks: String): Int? = teks.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()

    /** Jadwal sholat hari ini dalam teks jam lokal masjid, memakai [koreksi] yang sedang diedit. */
    fun pratinjau(masjid: Masjid, koreksi: MenitPerWaktu, tanggal: LocalDate): Map<WaktuSholat, String> {
        val zona = ZonaWaktu.dari(masjid.timezone).zone
        val jadwal = PrayerCalculator().hitung(tanggal, masjid.lat, masjid.lng, zona, koreksi)
        return WaktuSholat.entries.associateWith { jadwal[it].format(FORMAT_JAM) }
    }
}
