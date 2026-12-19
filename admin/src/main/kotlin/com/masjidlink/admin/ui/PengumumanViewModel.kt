package com.masjidlink.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masjidlink.core.data.MasjidRepository
import com.masjidlink.core.model.Announcement
import com.masjidlink.core.model.MediaItem
import com.masjidlink.core.model.Penerima
import com.masjidlink.core.model.TautanGambar
import com.masjidlink.core.model.TautanVideo
import com.masjidlink.core.model.TipeMedia
import com.masjidlink.core.model.ZonaWaktu
import com.masjidlink.core.transfer.FileOffer
import com.masjidlink.core.transfer.LanSender
import com.masjidlink.core.transfer.Reply
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

@HiltViewModel
class PengumumanViewModel @Inject constructor(
    private val masjidRepo: MasjidRepository,
) : ViewModel() {

    data class UiState(
        val memuat: Boolean = true,
        val masjidId: String = "",
        val zona: ZoneId = ZonaWaktu.WIB.zone,
        val daftar: List<Announcement> = emptyList(),
        /** Metadata gambar milik masjid, kunci = id media. */
        val media: Map<String, MediaItem> = emptyMap(),
        /** Alamat penerima file semua TV masjid (diumumkan TV ke Firestore). */
        val penerima: List<Penerima> = emptyList(),
        val mengirim: Boolean = false,
        val progres: Float = 0f,
        val galat: String? = null,
        val info: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private var dimuatUntuk: String? = null

    fun muat(masjidId: String, timezone: String) {
        if (masjidId.isBlank() || dimuatUntuk == masjidId) return
        dimuatUntuk = masjidId
        _ui.update { it.copy(masjidId = masjidId, zona = ZonaWaktu.dari(timezone).zone) }
        viewModelScope.launch {
            // Tampilkan yang berakhir dalam 30 hari terakhir ke depan. Memakai EPOCH akan mengambil
            // 20 pengumuman terlama (urutan endAt naik, limit 20), sehingga yang baru bisa tidak muncul.
            masjidRepo.amatiPengumuman(masjidId, Instant.now().minus(Duration.ofDays(RIWAYAT_HARI)))
                .catch { e -> _ui.update { it.copy(memuat = false, galat = PesanGalat.dari(e, "Gagal memuat pengumuman.")) } }
                .collect { list -> _ui.update { it.copy(memuat = false, daftar = list.sortedByDescending { a -> a.startAt }) } }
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

    /**
     * [id] kosong untuk pengumuman baru. Tanggal berformat "2026-12-31 18:30" dalam zona masjid.
     * [mediaId] = gambar lama yang dipertahankan (null bila tanpa gambar). Bila [gambar] diisi, gambar itu
     * dikirim ke TV lewat [tujuan] dan menggantikan gambar lama.
     */
    fun simpan(
        id: String, judul: String, isi: String, mulai: String, selesai: String, prioritas: Int,
        mediaId: String?, gambar: GambarDipilih?, tujuan: TujuanTv?, imageUrl: String? = null,
        videoUrl: String? = null,
    ) {
        val s = _ui.value
        if (s.mengirim) return
        val hasil = PengumumanLogic.bangun(id, judul, isi, mulai, selesai, prioritas, s.zona)
        val videoBersih = videoUrl?.trim()?.takeIf { it.isNotEmpty() }
        val dasar = hasil.pengumuman?.copy(videoUrl = videoBersih)
        if (dasar == null) { _ui.update { it.copy(galat = hasil.galat, info = null) }; return }
        // Tautan Google Photos menggantikan gambar unggahan; keduanya tidak dipakai bersamaan.
        val urlBersih = if (gambar != null) null else imageUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (urlBersih != null && !TautanGambar.valid(urlBersih)) {
            _ui.update { it.copy(galat = TautanGambar.PESAN_TIDAK_VALID, info = null) }
            return
        }
        if (videoBersih != null && !TautanVideo.valid(videoBersih)) {
            _ui.update { it.copy(galat = TautanVideo.PESAN_TIDAK_VALID, info = null) }
            return
        }
        // Tujuan: TV hasil pindai QR bila ada; bila tidak, semua TV yang online di Firestore.
        val sasaran: List<TujuanTv> = if (gambar == null) emptyList() else tujuan?.let { listOf(it) }
            ?: s.penerima.filter { it.segar(Instant.now()) }.map { TujuanTv(it.host, it.port, it.token) }
        if (gambar != null && sasaran.isEmpty()) {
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
        val mediaLama = s.daftar.firstOrNull { id.isNotBlank() && it.id == id }?.mediaId

        if (gambar == null) {
            val mediaPakai = if (urlBersih != null) null else mediaId
            val a = dasar.copy(mediaId = mediaPakai, imageUrl = urlBersih)
            _ui.update { it.copy(galat = null, info = "Pengumuman disimpan.") }
            // Masa aktif gambar mengikuti pengumuman, agar TV menghapus berkasnya saat pengumuman berakhir.
            mediaPakai?.let { mid ->
                s.media[mid]?.let { m ->
                    masjidRepo.simpanMedia(masjidId, m.copy(startAt = a.startAt, endAt = a.endAt)) { e -> galatSimpan(e) }
                }
            }
            masjidRepo.simpanPengumuman(masjidId, a) { e -> galatSimpan(e) }
            if (mediaLama != null && mediaLama != mediaPakai) masjidRepo.hapusMedia(masjidId, mediaLama) { }
            return
        }

        val mediaBaru = UUID.randomUUID().toString().replace("-", "")
        val item = MediaItem(
            id = mediaBaru, fileName = gambar.fileName, type = TipeMedia.IMAGE,
            sizeBytes = gambar.sizeBytes, sha256 = gambar.sha256, durationSec = DURASI_GAMBAR_DETIK,
            startAt = dasar.startAt, endAt = dasar.endAt,
        )
        val offer = FileOffer(mediaBaru, gambar.fileName, "image", gambar.sizeBytes, gambar.sha256)
        _ui.update { it.copy(mengirim = true, progres = 0f, galat = null, info = null) }
        viewModelScope.launch {
            // Metadata lebih dulu: TV hanya menyimpan berkas yang metadatanya aktif, jadi berkas baru tidak ikut terhapus.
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
                masjidRepo.hapusMedia(masjidId, mediaBaru) { }
                _ui.update {
                    it.copy(mengirim = false, info = null, galat = "Gambar gagal dikirim ke TV: ${balasan.message.ifBlank { "tidak diketahui" }}")
                }
                return@launch
            }
            gambar.file.delete()
            masjidRepo.simpanPengumuman(masjidId, dasar.copy(mediaId = mediaBaru)) { e -> galatSimpan(e) }
            if (mediaLama != null) masjidRepo.hapusMedia(masjidId, mediaLama) { }
            val info = if (gagal == 0) "Gambar terkirim ke TV dan pengumuman disimpan."
            else "Gambar terkirim ke ${hasilKirim.size - gagal} TV, $gagal TV gagal menerima (mungkin sedang mati). Pengumuman disimpan."
            _ui.update { it.copy(mengirim = false, galat = null, info = info) }
        }
    }

    private fun galatSimpan(e: Exception) =
        _ui.update { it.copy(info = null, galat = PesanGalat.dari(e, "Pengumuman tidak dapat disimpan.")) }

    fun hapus(a: Announcement) {
        _ui.update { it.copy(galat = null, info = "Pengumuman \"${a.title}\" dihapus.") }
        a.mediaId?.let { mid -> masjidRepo.hapusMedia(_ui.value.masjidId, mid) { } }
        masjidRepo.hapusPengumuman(_ui.value.masjidId, a.id) { e ->
            _ui.update { it.copy(info = null, galat = PesanGalat.dari(e, "Pengumuman tidak dapat dihapus.")) }
        }
    }

    fun hapusPesan() = _ui.update { it.copy(galat = null, info = null) }

    private companion object {
        const val RIWAYAT_HARI = 30L
        const val DURASI_GAMBAR_DETIK = 12
    }
}

/** Logika murni pengumuman: validasi, penguraian tanggal, dan status tayang. */
object PengumumanLogic {
    const val JUDUL_MAKS = 120
    const val ISI_MAKS = 1000
    const val PRIORITAS_MAKS = 10
    const val FORMAT = "yyyy-MM-dd HH:mm"
    private val FORMAT_TANGGAL = DateTimeFormatter.ofPattern(FORMAT)

    class Hasil(val pengumuman: Announcement?, val galat: String?)

    fun uraiWaktu(teks: String, zona: ZoneId): Instant? = try {
        LocalDateTime.parse(teks.trim(), FORMAT_TANGGAL).atZone(zona).toInstant()
    } catch (e: DateTimeParseException) { null }

    fun tampilkanWaktu(t: Instant, zona: ZoneId): String = FORMAT_TANGGAL.format(t.atZone(zona))

    fun bangun(
        id: String, judul: String, isi: String, mulai: String, selesai: String,
        prioritas: Int, zona: ZoneId,
    ): Hasil {
        fun salah(p: String) = Hasil(null, p)
        if (judul.isBlank()) return salah("Judul pengumuman belum diisi.")
        if (judul.trim().length > JUDUL_MAKS) return salah("Judul terlalu panjang (maksimal $JUDUL_MAKS huruf).")
        if (isi.length > ISI_MAKS) return salah("Isi terlalu panjang (${isi.length} dari $ISI_MAKS huruf).")
        if (prioritas !in 0..PRIORITAS_MAKS) return salah("Prioritas harus antara 0 dan $PRIORITAS_MAKS.")
        val m = uraiWaktu(mulai, zona)
            ?: return salah("Tanggal mulai salah. Tulis seperti: 2026-12-31 18:30")
        val s = uraiWaktu(selesai, zona)
            ?: return salah("Tanggal selesai salah. Tulis seperti: 2026-12-31 18:30")
        if (!s.isAfter(m)) return salah("Waktu selesai harus setelah waktu mulai.")
        return Hasil(Announcement(id = id, title = judul.trim(), body = isi.trim(), startAt = m, endAt = s, priority = prioritas), null)
    }

    /** Status tayang untuk label di daftar. */
    fun status(a: Announcement, sekarang: Instant): String = when {
        sekarang.isBefore(a.startAt) -> "Belum tayang"
        sekarang.isBefore(a.endAt) -> "Sedang tayang"
        else -> "Sudah berakhir"
    }
}
