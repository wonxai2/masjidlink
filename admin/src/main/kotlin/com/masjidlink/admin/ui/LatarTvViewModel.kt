package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.MediaItem
import com.masjidlink.core.model.Penerima
import com.masjidlink.core.model.TipeMedia
import com.masjidlink.core.transfer.FileOffer
import com.masjidlink.core.transfer.LanSender
import com.masjidlink.core.transfer.Reply
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/** Mengatur gambar latar bawaan TV: gambar dikirim ke TV lewat Wi-Fi, lalu ID-nya disimpan di config. */
@HiltViewModel
class LatarTvViewModel @Inject constructor(
    private val masjidRepo: MasjidRepository,
) : ViewModel() {

    data class UiState(
        val memuat: Boolean = true,
        val masjidId: String = "",
        /** ID media latar yang sedang dipakai; kosong = gambar bawaan aplikasi. */
        val latarMediaId: String = "",
        val media: Map<String, MediaItem> = emptyMap(),
        val penerima: List<Penerima> = emptyList(),
        val mengirim: Boolean = false,
        val progres: Float = 0f,
        val galat: String? = null,
        val info: String? = null,
    ) {
        val latarSaatIni: MediaItem? get() = media[latarMediaId]
    }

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
                .collect { c -> _ui.update { it.copy(memuat = false, latarMediaId = c.latarMediaId) } }
        }
        viewModelScope.launch {
            masjidRepo.amatiMedia(masjidId, Instant.now().minus(Duration.ofDays(RIWAYAT_HARI)))
                .catch { }
                .collect { list -> _ui.update { it.copy(media = list.associateBy { m -> m.id }) } }
        }
        viewModelScope.launch {
            masjidRepo.amatiPenerima(masjidId)
                .catch { }
                .collect { list -> _ui.update { it.copy(penerima = list) } }
        }
    }

    /** Mengirim [gambar] ke TV (hasil pindai QR bila ada, bila tidak semua TV yang online) lalu menjadikannya latar. */
    fun ganti(gambar: GambarDipilih, tujuan: TujuanTv?) {
        val s = _ui.value
        if (s.mengirim) return
        val sasaran: List<TujuanTv> = tujuan?.let { listOf(it) }
            ?: s.penerima.filter { it.segar(Instant.now()) }.map { TujuanTv(it.host, it.port, it.token) }
        if (sasaran.isEmpty()) {
            _ui.update {
                it.copy(
                    galat = "Tidak ada TV yang online. Pastikan TV menyala dan memakai Wi-Fi yang sama dengan HP ini, " +
                        "atau pindai QR \"Terima file\" di layar TV.",
                    info = null,
                )
            }
            return
        }
        val masjidId = s.masjidId
        val lama = s.latarMediaId
        val baru = UUID.randomUUID().toString().replace("-", "")
        // Masa aktif panjang agar TV tidak menghapus berkas latar sebagai media kedaluwarsa.
        val item = MediaItem(
            id = baru, fileName = gambar.fileName, type = TipeMedia.IMAGE,
            sizeBytes = gambar.sizeBytes, sha256 = gambar.sha256, durationSec = DURASI_DETIK,
            startAt = Instant.now().minus(Duration.ofDays(1)), endAt = AKHIR_LATAR,
        )
        val offer = FileOffer(baru, gambar.fileName, "image", gambar.sizeBytes, gambar.sha256)
        _ui.update { it.copy(mengirim = true, progres = 0f, galat = null, info = null) }
        viewModelScope.launch {
            // Metadata lebih dulu: TV hanya menyimpan berkas yang metadatanya aktif.
            masjidRepo.simpanMedia(masjidId, item) { e -> galatSimpan(e) }
            val hasilKirim = sasaran.mapIndexed { i, t ->
                try {
                    LanSender.kirim(t.host, t.port, t.token, gambar.file, offer) { p ->
                        _ui.update { it.copy(progres = ((i + p) / sasaran.size).coerceIn(0f, 1f)) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Reply(false, "Tidak bisa tersambung ke TV. Pastikan HP dan TV memakai Wi-Fi yang sama dan TV sedang menyala.")
                }
            }
            val balasan = hasilKirim.firstOrNull { it.ok } ?: hasilKirim.first()
            val gagal = hasilKirim.count { !it.ok }
            if (!balasan.ok) {
                masjidRepo.hapusMedia(masjidId, baru) { }
                _ui.update {
                    it.copy(mengirim = false, info = null, galat = "Gambar gagal dikirim ke TV: ${balasan.message.ifBlank { "tidak diketahui" }}")
                }
                return@launch
            }
            gambar.file.delete()
            masjidRepo.simpanLatarMedia(masjidId, baru) { e -> galatSimpan(e) }
            if (lama.isNotBlank()) masjidRepo.hapusMedia(masjidId, lama) { }
            val info = if (gagal == 0) "Gambar latar terkirim ke TV dan disimpan."
            else "Gambar latar terkirim ke ${hasilKirim.size - gagal} TV, $gagal TV gagal menerima (mungkin sedang mati)."
            _ui.update { it.copy(mengirim = false, galat = null, info = info) }
        }
    }

    /** Kembali memakai gambar bawaan aplikasi. */
    fun pakaiBawaan() {
        val s = _ui.value
        if (s.mengirim || s.latarMediaId.isBlank()) return
        masjidRepo.simpanLatarMedia(s.masjidId, "") { e -> galatSimpan(e) }
        masjidRepo.hapusMedia(s.masjidId, s.latarMediaId) { }
        _ui.update { it.copy(galat = null, info = "TV kembali memakai gambar bawaan aplikasi.") }
    }

    private fun galatSimpan(e: Exception) =
        _ui.update { it.copy(info = null, galat = PesanGalat.dari(e, "Gambar latar tidak dapat disimpan.")) }

    fun hapusPesan() = _ui.update { it.copy(galat = null, info = null) }

    private companion object {
        const val RIWAYAT_HARI = 30L
        const val DURASI_DETIK = 12
        val AKHIR_LATAR: Instant = Instant.parse("2099-12-31T00:00:00Z")
    }
}
